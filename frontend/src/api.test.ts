import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, resetAuthStateForTests, setOnSessionExpired } from './api';
import type { AuthResponse } from './types';

function makeAuthResponse(accessToken: string, email = 'ana@gimnasio.local'): AuthResponse {
  return {
    accessToken,
    tokenType: 'Bearer',
    expiresInSeconds: 900,
    usuario: {
      id: 1,
      email,
      nombre: 'Ana',
      rol: 'USER',
    },
  };
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('api — autenticación en memoria, CSRF y single-flight refresh', () => {
  const fetchMock = vi.fn<typeof fetch>();
  const storageStub = () => {
    const data = new Map<string, string>();
    return {
      get length() {
        return data.size;
      },
      clear: () => data.clear(),
      getItem: (key: string) => data.get(key) ?? null,
      key: (index: number) => Array.from(data.keys())[index] ?? null,
      removeItem: (key: string) => {
        data.delete(key);
      },
      setItem: (key: string, value: string) => {
        data.set(key, value);
      },
    } satisfies Storage;
  };
  let mockLocalStorage: Storage;
  let mockSessionStorage: Storage;

  beforeEach(() => {
    resetAuthStateForTests();
    mockLocalStorage = storageStub();
    mockSessionStorage = storageStub();
    vi.stubGlobal('localStorage', mockLocalStorage);
    vi.stubGlobal('sessionStorage', mockSessionStorage);
    document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/';
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('mantiene el accessToken solo en memoria tras login, registrar y restaurarSesion', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-login')));
    await api.login({ email: 'ana@gimnasio.local', password: 'password123' });
    expect(mockLocalStorage.length).toBe(0);
    expect(mockSessionStorage.length).toBe(0);

    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-reg'), 201));
    await api.registrar({
      email: 'ana@gimnasio.local',
      nombre: 'Ana',
      password: 'password123',
    });
    expect(mockLocalStorage.length).toBe(0);
    expect(mockSessionStorage.length).toBe(0);

    document.cookie = 'XSRF-TOKEN=csrf-abc; path=/';
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-refresh')));
    await api.restaurarSesion();
    expect(mockLocalStorage.length).toBe(0);
    expect(mockSessionStorage.length).toBe(0);

    fetchMock.mockResolvedValueOnce(jsonResponse([]));
    await api.listarRutinas();

    const [, init] = fetchMock.mock.calls[3];
    const headers = new Headers(init?.headers);
    expect(headers.get('Authorization')).toBe('Bearer token-refresh');
    expect(headers.get('X-XSRF-TOKEN')).toBeNull();
  });

  it('solicita GET /api/auth/csrf si falta XSRF-TOKEN y luego llama a POST /api/auth/refresh', async () => {
    fetchMock.mockImplementationOnce(async () => {
      document.cookie = 'XSRF-TOKEN=csrf-nuevo-123; path=/';
      return new Response(null, { status: 204 });
    });
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-restaurado')));

    const session = await api.restaurarSesion();

    expect(session?.accessToken).toBe('token-restaurado');
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/auth/csrf');
    expect(fetchMock.mock.calls[0][1]).toMatchObject({
      method: 'GET',
      credentials: 'include',
    });

    const [refreshUrl, refreshInit] = fetchMock.mock.calls[1];
    expect(refreshUrl).toBe('/api/auth/refresh');
    expect(refreshInit).toMatchObject({
      method: 'POST',
      credentials: 'include',
    });
    expect(new Headers(refreshInit?.headers).get('X-XSRF-TOKEN')).toBe('csrf-nuevo-123');
  });

  it('devuelve null en restaurarSesion cuando el backend responde 401', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    fetchMock.mockResolvedValueOnce(jsonResponse({ detail: 'Invalid refresh token' }, 401));

    await expect(api.restaurarSesion()).resolves.toBeNull();
  });

  it('deduplica refresh concurrente (single-flight) y reintenta ambas llamadas protegidas una vez', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-viejo')));
    await api.login({ email: 'ana@gimnasio.local', password: 'password123' });

    let resolverRefresh!: (res: Response) => void;
    const refreshPromise = new Promise<Response>((resolve) => {
      resolverRefresh = resolve;
    });

    fetchMock.mockImplementation(async (input, init) => {
      const url = String(input);
      const auth = new Headers(init?.headers).get('Authorization');

      if (url === '/api/auth/refresh') {
        return refreshPromise;
      }
      if (auth === 'Bearer token-viejo') {
        return jsonResponse({ detail: 'Authentication required' }, 401);
      }
      if (url === '/api/rutinas' && auth === 'Bearer token-nuevo') {
        return jsonResponse([{ id: 10, nombre: 'Empuje A' }]);
      }
      if (url === '/api/ejercicios' && auth === 'Bearer token-nuevo') {
        return jsonResponse([
          { id: 1, nombre: 'Press de banca', medioUrl: null, medioTipo: null, catalogo: true },
        ]);
      }
      throw new Error(`Unexpected fetch: ${url} (${auth})`);
    });

    const promesa = Promise.all([api.listarRutinas(), api.listarEjercicios()]);
    await Promise.resolve();
    resolverRefresh(jsonResponse(makeAuthResponse('token-nuevo')));

    const [rutinas, ejercicios] = await promesa;
    expect(rutinas).toEqual([{ id: 10, nombre: 'Empuje A' }]);
    expect(ejercicios).toHaveLength(1);

    const refreshCalls = fetchMock.mock.calls.filter(([url]) => url === '/api/auth/refresh');
    expect(refreshCalls).toHaveLength(1);
  });

  it('no entra en bucle infinito si el reintento también devuelve 401', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    const onExpired = vi.fn();
    setOnSessionExpired(onExpired);

    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-viejo')));
    await api.login({ email: 'ana@gimnasio.local', password: 'password123' });

    fetchMock.mockImplementation(async (input) => {
      if (input === '/api/auth/refresh') {
        return jsonResponse(makeAuthResponse('token-todavia-invalido'));
      }
      return jsonResponse({ detail: 'Authentication required' }, 401);
    });

    await expect(api.listarRutinas()).rejects.toThrow('Tu sesión expiró. Iniciá sesión nuevamente.');
    const refreshCalls = fetchMock.mock.calls.filter(([url]) => url === '/api/auth/refresh');
    expect(refreshCalls).toHaveLength(1);
    expect(onExpired).toHaveBeenCalledTimes(1);
  });

  it('no refresca ni cierra sesión en PATCH /api/auth/me/password si la contraseña actual es incorrecta', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    const onExpired = vi.fn();
    setOnSessionExpired(onExpired);

    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-valido')));
    await api.login({ email: 'ana@gimnasio.local', password: 'password123' });

    fetchMock.mockResolvedValueOnce(
      jsonResponse({ detail: 'La contraseña actual es incorrecta' }, 401)
    );

    await expect(
      api.cambiarPassword({ passwordActual: 'mala', passwordNueva: 'nueva1234' })
    ).rejects.toThrow('La contraseña actual es incorrecta');

    expect(onExpired).not.toHaveBeenCalled();
    expect(fetchMock.mock.calls.filter(([url]) => url === '/api/auth/refresh')).toHaveLength(0);
  });

  it('refresca y reintenta PATCH /api/auth/me/password si detail es Authentication required y limpia token al tener éxito', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-expirado')));
    await api.login({ email: 'ana@gimnasio.local', password: 'password123' });

    fetchMock
      .mockResolvedValueOnce(jsonResponse({ detail: 'Authentication required' }, 401))
      .mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-renovado')))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));

    await api.cambiarPassword({ passwordActual: 'password123', passwordNueva: 'nueva1234' });

    const refreshCalls = fetchMock.mock.calls.filter(([url]) => url === '/api/auth/refresh');
    expect(refreshCalls).toHaveLength(1);

    const [, retryInit] = fetchMock.mock.calls[3];
    expect(retryInit?.credentials).toBe('include');
    expect(new Headers(retryInit?.headers).get('Authorization')).toBe('Bearer token-renovado');

    // Token must be cleared after successful password change.
    fetchMock.mockResolvedValueOnce(jsonResponse([]));
    await api.listarRutinas();
    const [, afterPwdInit] = fetchMock.mock.calls[4];
    expect(new Headers(afterPwdInit?.headers).get('Authorization')).toBeNull();
  });

  it('no reenvía la creación con la cuenta de otra pestaña al renovar', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    const onExpired = vi.fn();
    setOnSessionExpired(onExpired);
    const otraCuenta = makeAuthResponse('token-b', 'b@gimnasio.local');
    otraCuenta.usuario.id = 2;
    fetchMock
      .mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-a')))
      .mockResolvedValueOnce(jsonResponse({}, 401))
      .mockResolvedValueOnce(jsonResponse(otraCuenta))
      .mockResolvedValueOnce(jsonResponse([]));

    await api.restaurarSesion();
    await expect(api.crearRutina('Privada')).rejects.toThrow('Tu sesión expiró');
    expect(onExpired).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls.filter(([url]) => url === '/api/rutinas')).toHaveLength(1);
    await api.listarRutinas();
    expect(new Headers(fetchMock.mock.calls[3][1]?.headers).has('Authorization')).toBe(false);
  });

  it('propaga fallos HTTP y de red al cerrar sesión', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    fetchMock.mockResolvedValueOnce(jsonResponse({}, 503)).mockRejectedValueOnce(new Error('Sin red'));
    await expect(api.logout()).rejects.toThrow('503');
    await expect(api.logout()).rejects.toThrow('Sin red');
  });

  it('logout envía X-XSRF-TOKEN, limpia accessToken y descarta un refresh en vuelo via authEpoch', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-logout; path=/';
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-inicial')));
    await api.login({ email: 'ana@gimnasio.local', password: 'password123' });

    let resolverRefresh!: (res: Response) => void;
    fetchMock.mockImplementationOnce(
      () =>
        new Promise<Response>((resolve) => {
          resolverRefresh = resolve;
        })
    );
    const refreshEnVuelo = api.restaurarSesion();

    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    await api.logout();

    const [logoutUrl, logoutInit] = fetchMock.mock.calls[2];
    expect(logoutUrl).toBe('/api/auth/logout');
    expect(logoutInit).toMatchObject({
      method: 'POST',
      credentials: 'include',
    });
    expect(new Headers(logoutInit?.headers).get('X-XSRF-TOKEN')).toBe('csrf-logout');

    resolverRefresh(jsonResponse(makeAuthResponse('token-resucitado')));
    await expect(refreshEnVuelo).resolves.toBeNull();

    fetchMock.mockResolvedValueOnce(jsonResponse([]));
    await api.listarRutinas();
    const [, afterLogoutInit] = fetchMock.mock.calls[3];
    expect(new Headers(afterLogoutInit?.headers).get('Authorization')).toBeNull();
  });

  it('ignora un 401 obsoleto si authEpoch cambió tras logout sin disparar /api/auth/refresh', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    const onExpired = vi.fn();
    setOnSessionExpired(onExpired);

    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-user-a')));
    await api.login({ email: 'a@gimnasio.local', password: 'password123' });

    let resolverVieja!: (res: Response) => void;
    fetchMock.mockImplementationOnce(
      () =>
        new Promise<Response>((resolve) => {
          resolverVieja = resolve;
        })
    );
    const llamadaVieja = api.listarRutinas();

    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    await api.logout();

    resolverVieja(jsonResponse({ detail: 'Authentication required' }, 401));
    await expect(llamadaVieja).rejects.toThrow('Tu sesión expiró. Iniciá sesión nuevamente.');
    expect(fetchMock.mock.calls.filter(([url]) => url === '/api/auth/refresh')).toHaveLength(0);
    expect(onExpired).not.toHaveBeenCalled();
  });

  it('no reutiliza un refreshInFlight de un authEpoch anterior cuando inicia otro usuario', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    let resolverRefreshA!: (res: Response) => void;
    let refreshCount = 0;

    fetchMock.mockImplementation(async (input) => {
      if (input === '/api/auth/login') {
        return jsonResponse(makeAuthResponse('token-user-b', 'b@gimnasio.local'));
      }
      if (input === '/api/auth/refresh') {
        refreshCount += 1;
        if (refreshCount === 1) {
          return new Promise<Response>((resolve) => {
            resolverRefreshA = resolve;
          });
        }
        return jsonResponse(makeAuthResponse('token-user-b-renovado', 'b@gimnasio.local'));
      }
      throw new Error(`Unexpected fetch: ${String(input)}`);
    });

    const refreshA = api.restaurarSesion();
    await Promise.resolve();

    await api.login({ email: 'b@gimnasio.local', password: 'password123' });

    const refreshB = api.restaurarSesion();
    await Promise.resolve();

    resolverRefreshA(jsonResponse(makeAuthResponse('token-user-a-viejo', 'a@gimnasio.local')));

    await expect(refreshA).resolves.toBeNull();
    const resB = await refreshB;
    expect(resB?.accessToken).toBe('token-user-b-renovado');
    expect(refreshCount).toBe(2);
  });
});
