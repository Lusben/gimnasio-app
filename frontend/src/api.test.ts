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

function stubWebLocks() {
  const queues = new Map<string, Promise<unknown>>();
  const request = vi.fn((name: string, _options: LockOptions, work: () => Promise<unknown>) => {
    const operation = (queues.get(name) ?? Promise.resolve()).then(work);
    queues.set(name, operation.catch(() => {}));
    return operation;
  });
  vi.stubGlobal('navigator', { locks: { request } });
  return request;
}

const nuevoAcceso = {
  email: 'b@gimnasio.local',
  nombre: 'Beto',
  password: 'password123',
};

const cambioPassword = { passwordActual: 'password123', passwordNueva: 'nueva1234' };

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
    vi.useRealTimers();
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
    const requestLock = stubWebLocks();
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
    expect(requestLock).toHaveBeenCalledTimes(4); // Login, PATCH, refresh, PATCH.
    expect(new Set(requestLock.mock.calls.map(([name]) => name)).size).toBe(1);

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

  it('espera el bloqueo de refresh de otra pestaña antes de leer CSRF y renueva una vez', async () => {
    let liberarBloqueo!: () => void;
    const otraPestana = new Promise<void>((resolve) => { liberarBloqueo = resolve; });
    const requestLock = vi.fn(async (_name: string, _options: LockOptions, work: () => Promise<unknown>) => {
      await otraPestana;
      return work();
    });
    vi.stubGlobal('navigator', { locks: { request: requestLock } });
    fetchMock.mockResolvedValue(jsonResponse(makeAuthResponse('token-renovado')));

    const refresh = api.restaurarSesion();
    const simultaneo = api.restaurarSesion();
    await Promise.resolve();
    const lockRequestsBeforeRelease = requestLock.mock.calls.length;
    const fetchesBeforeRelease = fetchMock.mock.calls.length;

    document.cookie = 'XSRF-TOKEN=csrf-otra-pestana; path=/';
    liberarBloqueo();
    await expect(refresh).resolves.toMatchObject({ accessToken: 'token-renovado' });
    await expect(simultaneo).resolves.toMatchObject({ accessToken: 'token-renovado' });
    expect(lockRequestsBeforeRelease).toBe(1);
    expect(fetchesBeforeRelease).toBe(0);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(new Headers(fetchMock.mock.calls[0][1]?.headers).get('X-XSRF-TOKEN'))
      .toBe('csrf-otra-pestana');
  });

  it.each([
    ['login', true], ['registrar', true], ['login', false], ['registrar', false],
  ] as const)('procesa Set-Cookie del PATCH antes de %s (Web Locks: %s)', async (acceso, conWebLocks) => {
    if (conWebLocks) stubWebLocks();
    else vi.stubGlobal('navigator', {});
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-viejo')));
    await api.login({ email: 'ana@gimnasio.local', password: 'password123' });

    let cookieRefresh: string | null = 'cookie-vieja';
    let responderCambio!: () => void;
    let avisarInicio!: () => void;
    const cambioIniciado = new Promise<void>((resolve) => { avisarInicio = resolve; });
    fetchMock.mockImplementation(async (url) => {
      if (url === '/api/auth/me/password') {
        return new Promise((resolve) => {
          responderCambio = () => {
            cookieRefresh = null; // Set-Cookie de borrado del PATCH exitoso.
            resolve(new Response(null, { status: 204 }));
          };
          avisarInicio();
        });
      }
      const rutaAcceso = acceso === 'login' ? '/api/auth/login' : '/api/auth/register';
      if (url !== rutaAcceso) throw new Error(`Fetch inesperado: ${String(url)}`);
      cookieRefresh = 'cookie-nueva'; // Set-Cookie de login/register.
      const sesionNueva = makeAuthResponse('token-nuevo', nuevoAcceso.email);
      sesionNueva.usuario.id = 2;
      return jsonResponse(sesionNueva);
    });

    const cambio = api.cambiarPassword(cambioPassword);
    await cambioIniciado;
    const accesoNuevo = api[acceso](nuevoAcceso);
    await Promise.resolve();
    responderCambio();
    await Promise.all([cambio, accesoNuevo]);
    expect(cookieRefresh).toBe('cookie-nueva');
  });

  it('no deja que un resultado tardío de cambio de contraseña borre la sesión nueva', async () => {
    const requestLock = stubWebLocks();
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-viejo')));
    await api.login({ email: 'ana@gimnasio.local', password: 'password123' });

    // Deliver the PATCH result to the caller late, after its cookie write and lock release.
    let entregarResultado!: () => void;
    const resultadoPendiente = new Promise<void>((resolve) => { entregarResultado = resolve; });
    const enqueue = requestLock.getMockImplementation()!;
    requestLock.mockImplementationOnce((name, options, work) =>
      enqueue(name, options, work).then(async (result) => {
        await resultadoPendiente;
        return result;
      }),
    );
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    const cambio = api.cambiarPassword(cambioPassword);

    const otraCuenta = makeAuthResponse('token-nuevo', nuevoAcceso.email);
    otraCuenta.usuario.id = 2;
    fetchMock.mockResolvedValueOnce(jsonResponse(otraCuenta));
    await api.login(nuevoAcceso);
    entregarResultado();
    await cambio;

    fetchMock.mockResolvedValueOnce(jsonResponse([]));
    await api.listarRutinas();
    expect(new Headers(fetchMock.mock.lastCall?.[1]?.headers).get('Authorization'))
      .toBe('Bearer token-nuevo');
  });

  it('descarta el PATCH encolado si un login que lo precede cambia de sesión', async () => {
    stubWebLocks();
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-viejo')));
    await api.login({ email: 'ana@gimnasio.local', password: 'password123' });

    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-nuevo', nuevoAcceso.email)));
    const acceso = api.login(nuevoAcceso);
    const cambio = expect(api.cambiarPassword(cambioPassword)).rejects.toThrow('Tu sesión expiró');
    await acceso;
    await cambio;
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/auth/login', '/api/auth/login']);
  });

  it('aborta un PATCH colgado y permite que el siguiente acceso use el bloqueo', async () => {
    vi.useFakeTimers();
    stubWebLocks();
    let responderCambio!: () => void;
    fetchMock.mockImplementationOnce(() => new Promise((resolve) => {
      responderCambio = () => resolve(new Response(null, { status: 204 }));
    }));
    const cambio = expect(api.cambiarPassword(cambioPassword)).rejects.toThrow('actualizar la contraseña');
    await vi.advanceTimersByTimeAsync(7_999);
    const [url, patch] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/auth/me/password');
    expect(patch?.signal?.aborted).toBe(false);

    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-nuevo', nuevoAcceso.email)));
    const acceso = api.login(nuevoAcceso);
    await vi.advanceTimersByTimeAsync(1);
    await cambio;
    await expect(acceso).resolves.toMatchObject({ accessToken: 'token-nuevo' });
    expect(patch?.signal?.aborted).toBe(true);
    responderCambio();

    fetchMock.mockResolvedValueOnce(jsonResponse([]));
    await api.listarRutinas();
    expect(new Headers(fetchMock.mock.lastCall?.[1]?.headers).get('Authorization'))
      .toBe('Bearer token-nuevo');
  });

  it('acota la espera de CSRF, aborta y permite reintentar sin enviar el cierre obsoleto', async () => {
    vi.useFakeTimers();
    let resolverCsrf!: (response: Response) => void;
    fetchMock.mockReturnValueOnce(new Promise((resolve) => { resolverCsrf = resolve; }));
    const resultado = vi.fn();
    const logout = api.logout().then(() => resultado(null), resultado);
    await vi.runAllTimersAsync();

    const [csrfUrl, csrfInit] = fetchMock.mock.calls[0];
    expect(csrfUrl).toBe('/api/auth/csrf');
    expect(csrfInit?.signal?.aborted).toBe(true);
    expect(resultado.mock.calls[0]?.[0]).toBeInstanceOf(Error);
    expect(resultado.mock.calls[0]?.[0].message).toContain('cerrar la sesión');
    await logout;

    document.cookie = 'XSRF-TOKEN=csrf-reintento; path=/';
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    await api.logout();
    resolverCsrf(new Response(null, { status: 204 }));
    await Promise.resolve();
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/auth/csrf', '/api/auth/logout']);
  });

  it('comparte el límite de ocho segundos entre CSRF y el POST de cierre', async () => {
    vi.useFakeTimers();
    fetchMock.mockImplementationOnce(() => new Promise((resolve) => {
      setTimeout(() => {
        document.cookie = 'XSRF-TOKEN=csrf-tardio; path=/';
        resolve(new Response(null, { status: 204 }));
      }, 6_000);
    }));
    fetchMock.mockReturnValueOnce(new Promise(() => {}));
    const resultado = vi.fn();
    const logout = api.logout().then(() => resultado(null), resultado);

    await vi.advanceTimersByTimeAsync(7_999);
    expect(resultado).not.toHaveBeenCalled();
    const [[, csrf], [url, cierre]] = fetchMock.mock.calls;
    expect(url).toBe('/api/auth/logout');
    expect(cierre?.signal).toBe(csrf?.signal);
    expect(cierre?.signal?.aborted).toBe(false);

    await vi.advanceTimersByTimeAsync(1);
    expect(resultado.mock.calls[0]?.[0].message).toContain('cerrar la sesión');
    expect(cierre?.signal?.aborted).toBe(true);
    await logout;
  });

  it('el cierre comparte el bloqueo de refresh y vence aun si no lo consigue', async () => {
    vi.useFakeTimers();
    const requestLock = vi.fn(async (_name: string, _options: LockOptions, work: () => Promise<unknown>) => work());
    vi.stubGlobal('navigator', { locks: { request: requestLock } });
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    fetchMock.mockResolvedValueOnce(jsonResponse(makeAuthResponse('token-refresh')));
    await api.restaurarSesion();

    let liberarBloqueo!: () => void;
    const espera = new Promise<void>((resolve) => { liberarBloqueo = resolve; });
    requestLock.mockImplementationOnce(async (_name, _options, work) => {
      await espera;
      return work();
    });
    const resultado = vi.fn();
    const logout = api.logout().then(() => resultado(null), resultado);
    await vi.advanceTimersByTimeAsync(8_000);
    expect(resultado.mock.calls[0]?.[0].message).toContain('cerrar la sesión');
    expect(requestLock.mock.calls[1][0]).toBe(requestLock.mock.calls[0][0]);
    expect(requestLock.mock.calls[1][1].signal?.aborted).toBe(true);
    liberarBloqueo();
    await logout;
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('no solapa cambios de contraseña y cierres ni permite refrescar durante el cierre', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    const payload = { passwordActual: 'password123', passwordNueva: 'nueva1234' };
    let resolverCambio!: (response: Response) => void;
    fetchMock.mockReturnValueOnce(new Promise((resolve) => { resolverCambio = resolve; }));
    const cambio = api.cambiarPassword(payload);
    await expect(api.logout()).rejects.toThrow('operación de cuenta');
    await expect(api.cambiarPassword(payload)).rejects.toThrow('operación de cuenta');
    expect(fetchMock).toHaveBeenCalledTimes(1);
    resolverCambio(new Response(null, { status: 204 }));
    await cambio;

    let resolverCierre!: (response: Response) => void;
    fetchMock.mockReturnValueOnce(new Promise((resolve) => { resolverCierre = resolve; }));
    const logout = api.logout();
    await expect(api.cambiarPassword(payload)).rejects.toThrow('operación de cuenta');
    await expect(api.restaurarSesion()).resolves.toBeNull();
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/auth/me/password', '/api/auth/logout']);
    resolverCierre(new Response(null, { status: 204 }));
    await logout;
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
    await Promise.resolve();

    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    const logoutPromise = api.logout();
    // Without Web Locks, logout waits behind the in-flight refresh in localCookieQueue.
    await Promise.resolve();
    resolverRefresh(jsonResponse(makeAuthResponse('token-resucitado')));

    await expect(refreshEnVuelo).resolves.toBeNull();
    await logoutPromise;

    const [logoutUrl, logoutInit] = fetchMock.mock.calls[2];
    expect(logoutUrl).toBe('/api/auth/logout');
    expect(logoutInit).toMatchObject({
      method: 'POST',
      credentials: 'include',
    });
    expect(new Headers(logoutInit?.headers).get('X-XSRF-TOKEN')).toBe('csrf-logout');

    fetchMock.mockResolvedValueOnce(jsonResponse([]));
    await api.listarRutinas();
    const [, afterLogoutInit] = fetchMock.mock.calls[3];
    expect(new Headers(afterLogoutInit?.headers).get('Authorization')).toBeNull();
  });

  it('sin Web Locks serializa refresh, logout y login en la cola local de la pestaña', async () => {
    vi.stubGlobal('navigator', {});
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';

    const order: string[] = [];
    let resolverRefresh!: (res: Response) => void;
    fetchMock.mockImplementation(async (input) => {
      if (input === '/api/auth/refresh') {
        order.push('refresh-start');
        return new Promise<Response>((resolve) => {
          resolverRefresh = resolve;
        });
      }
      if (input === '/api/auth/login') {
        order.push('login-start');
        return jsonResponse(makeAuthResponse('token-nuevo', nuevoAcceso.email));
      }
      if (input === '/api/auth/logout') {
        order.push('logout-start');
        return new Response(null, { status: 204 });
      }
      throw new Error(`Fetch inesperado: ${String(input)}`);
    });

    const refresh = api.restaurarSesion();
    await Promise.resolve();
    const login = api.login(nuevoAcceso);
    const logout = api.logout();
    await Promise.resolve();

    // Neither login nor logout may start while refresh still holds localCookieQueue.
    expect(order).toEqual(['refresh-start']);

    resolverRefresh(jsonResponse(makeAuthResponse('token-viejo')));
    await expect(refresh).resolves.toBeNull();
    await login;
    await logout;
    expect(order).toEqual(['refresh-start', 'login-start', 'logout-start']);
  });

  it('omite el reintento de logout si otra pestaña reemplazó la sesión vía BroadcastChannel', async () => {
    const channels = new Map<string, Set<MockBroadcastChannel>>();
    class MockBroadcastChannel {
      name: string;
      onmessage: ((event: MessageEvent) => void) | null = null;
      constructor(name: string) {
        this.name = name;
        let peers = channels.get(name);
        if (!peers) {
          peers = new Set();
          channels.set(name, peers);
        }
        peers.add(this);
      }
      postMessage(data: unknown) {
        for (const peer of channels.get(this.name) ?? []) {
          if (peer !== this) {
            peer.onmessage?.({ data } as MessageEvent);
          }
        }
      }
      close() {
        channels.get(this.name)?.delete(this);
      }
    }
    vi.stubGlobal('BroadcastChannel', MockBroadcastChannel);
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';

    const onExternal = vi.fn();
    const { setOnExternalSessionStarted } = await import('./api');
    setOnExternalSessionStarted(onExternal);

    fetchMock.mockRejectedValueOnce(new Error('Sin red'));
    await expect(api.logout()).rejects.toThrow('Sin red');

    // Simulate another tab completing login and broadcasting session replacement.
    const otherTabChannel = new MockBroadcastChannel('gimnasio:auth-session');
    otherTabChannel.postMessage({ type: 'session-replaced' });
    otherTabChannel.close();

    expect(onExternal).toHaveBeenCalledTimes(1);

    // Retrying logout must NOT hit POST /api/auth/logout and revoke the other tab's session.
    await api.logout();
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/auth/logout');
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

    const loginB = api.login({ email: 'b@gimnasio.local', password: 'password123' });
    await Promise.resolve();
    // Without Web Locks, loginB waits behind refreshA in localCookieQueue; resolve A first.
    resolverRefreshA(jsonResponse(makeAuthResponse('token-user-a-viejo', 'a@gimnasio.local')));
    await expect(refreshA).resolves.toMatchObject({ accessToken: 'token-user-a-viejo' });
    await loginB;

    const refreshB = api.restaurarSesion();
    const resB = await refreshB;
    expect(resB?.accessToken).toBe('token-user-b-renovado');
    expect(refreshCount).toBe(2);
  });

  it('no reutiliza un refreshInFlight de un authEpoch anterior cuando el resultado de A llega tarde', async () => {
    const requestLock = stubWebLocks();
    document.cookie = 'XSRF-TOKEN=csrf-123; path=/';
    let resolverEntregaA!: () => void;
    const entregaPendienteA = new Promise<void>((resolve) => {
      resolverEntregaA = resolve;
    });
    let refreshCount = 0;

    const enqueue = requestLock.getMockImplementation()!;
    requestLock.mockImplementationOnce((name, options, work) =>
      enqueue(name, options, work).then(async (result) => {
        await entregaPendienteA;
        return result;
      }),
    );

    fetchMock.mockImplementation(async (input) => {
      if (input === '/api/auth/login') {
        return jsonResponse(makeAuthResponse('token-user-b', 'b@gimnasio.local'));
      }
      if (input === '/api/auth/refresh') {
        refreshCount += 1;
        return jsonResponse(
          makeAuthResponse(
            refreshCount === 1 ? 'token-user-a-viejo' : 'token-user-b-renovado',
            refreshCount === 1 ? 'a@gimnasio.local' : 'b@gimnasio.local',
          ),
        );
      }
      throw new Error(`Unexpected fetch: ${String(input)}`);
    });

    const refreshA = api.restaurarSesion();
    await Promise.resolve();
    await api.login({ email: 'b@gimnasio.local', password: 'password123' });

    const refreshB = api.restaurarSesion();
    resolverEntregaA();

    await expect(refreshA).resolves.toMatchObject({ accessToken: 'token-user-a-viejo' });
    await expect(refreshB).resolves.toMatchObject({ accessToken: 'token-user-b-renovado' });
    expect(refreshCount).toBe(2);
  });
});
