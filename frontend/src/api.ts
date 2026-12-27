import type {
  ActualizarEjercicioPayload,
  AgregarEjercicioPayload,
  AuthResponse,
  CambiarPasswordPayload,
  CrearEjercicioPayload,
  Ejercicio,
  LoginPayload,
  RegisterPayload,
  RutinaDetalle,
  RutinaEjercicio,
  RutinaResumen,
} from './types';

const API_BASE = import.meta.env.VITE_API_URL ?? '';
const AUTH_ENTRY_POINT_ERROR = 'Authentication required';
const SESSION_EXPIRED_MESSAGE = 'Tu sesión expiró. Iniciá sesión nuevamente.';

interface ProblemDetail {
  detail?: string;
  errors?: string[];
}

interface RequestOptions {
  auth?: boolean;
  includeCredentials?: boolean;
  refreshOnlyOnAuthEntryPoint?: boolean;
  retried?: boolean;
}

// Keep the Access JWT strictly in memory (never localStorage, sessionStorage, or IndexedDB).
let session: AuthResponse | null = null;
let refreshInFlight: Promise<AuthResponse | null> | null = null;
let refreshInFlightEpoch: number | null = null;
let authEpoch = 0;
let onSessionExpiredHandler: (() => void) | null = null;

export function setOnSessionExpired(handler: (() => void) | null): void {
  onSessionExpiredHandler = handler;
}

export function resetAuthStateForTests(): void {
  session = null;
  refreshInFlight = null;
  refreshInFlightEpoch = null;
  authEpoch = 0;
  onSessionExpiredHandler = null;
}

function readCookie(name: string): string | null {
  if (typeof document === 'undefined' || !document.cookie) {
    return null;
  }
  const cookies = document.cookie.split(';');
  for (const part of cookies) {
    const trimmed = part.trim();
    const separatorIndex = trimmed.indexOf('=');
    if (separatorIndex === -1) continue;
    const cookieName = trimmed.slice(0, separatorIndex).trim();
    if (cookieName !== name) continue;
    const rawValue = trimmed.slice(separatorIndex + 1).trim();
    if (!rawValue) return null;
    try {
      return decodeURIComponent(rawValue);
    } catch {
      return rawValue;
    }
  }
  return null;
}

async function readProblemDetail(response: Response): Promise<ProblemDetail | null> {
  try {
    return (await response.clone().json()) as ProblemDetail;
  } catch {
    return null;
  }
}

async function extractErrorMessage(response: Response): Promise<string> {
  const problem = await readProblemDetail(response);
  if (problem?.errors?.length) {
    return problem.errors.join('. ');
  }
  if (problem?.detail) {
    return problem.detail;
  }
  return `Error HTTP ${response.status}`;
}

async function ensureCsrfToken(): Promise<string | null> {
  const existing = readCookie('XSRF-TOKEN');
  if (existing) {
    return existing;
  }

  const response = await fetch(`${API_BASE}/api/auth/csrf`, {
    method: 'GET',
    credentials: 'include',
  });
  if (!response.ok) {
    throw new Error(await extractErrorMessage(response));
  }
  return readCookie('XSRF-TOKEN');
}

async function doRefresh(epochAtStart: number): Promise<AuthResponse | null> {
  const xsrf = await ensureCsrfToken();
  const response = await fetch(`${API_BASE}/api/auth/refresh`, {
    method: 'POST',
    credentials: 'include',
    headers: xsrf ? { 'X-XSRF-TOKEN': xsrf } : undefined,
  });

  if (response.status === 401 || response.status === 403) {
    if (epochAtStart === authEpoch) {
      session = null;
    }
    return null;
  }

  if (!response.ok) {
    throw new Error(await extractErrorMessage(response));
  }

  const data = (await response.json()) as AuthResponse;
  // Discard refresh responses if login, logout, or password change happened while in flight.
  if (epochAtStart !== authEpoch) {
    return null;
  }

  if (session && data.usuario?.id !== session.usuario.id) {
    return null;
  }
  session = data;
  return data;
}

function refreshSingleFlight(): Promise<AuthResponse | null> {
  if (refreshInFlight && refreshInFlightEpoch === authEpoch) {
    return refreshInFlight;
  }
  const epochAtStart = authEpoch;
  const currentPromise = doRefresh(epochAtStart).finally(() => {
    if (refreshInFlight === currentPromise) {
      refreshInFlight = null;
      refreshInFlightEpoch = null;
    }
  });
  refreshInFlight = currentPromise;
  refreshInFlightEpoch = epochAtStart;
  return currentPromise;
}

function handleExpiredSession(epochAtStart: number): never {
  if (epochAtStart === authEpoch) {
    authEpoch += 1;
    session = null;
    onSessionExpiredHandler?.();
  }
  throw new Error(SESSION_EXPIRED_MESSAGE);
}

async function request<T>(
  path: string,
  init: RequestInit = {},
  options: RequestOptions = {}
): Promise<T> {
  const {
    auth = true,
    includeCredentials = false,
    refreshOnlyOnAuthEntryPoint = false,
    retried = false,
  } = options;
  const epochAtStart = authEpoch;

  const headers = new Headers(init.headers);
  if (init.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (auth && session?.accessToken) {
    headers.set('Authorization', `Bearer ${session.accessToken}`);
  }

  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers,
    credentials: includeCredentials ? 'include' : init.credentials,
  });

  if (response.status === 401 && auth) {
    if (epochAtStart !== authEpoch) {
      throw new Error(SESSION_EXPIRED_MESSAGE);
    }

    if (refreshOnlyOnAuthEntryPoint) {
      const problem = await readProblemDetail(response);
      if (problem?.detail !== AUTH_ENTRY_POINT_ERROR) {
        throw new Error(problem?.detail || 'Credenciales inválidas');
      }
    }

    if (!retried && session && epochAtStart === authEpoch) {
      const refreshed = await refreshSingleFlight();
      if (refreshed?.accessToken && epochAtStart === authEpoch) {
        return request<T>(path, init, { ...options, retried: true });
      }
    }

    handleExpiredSession(epochAtStart);
  }

  if (!response.ok) {
    throw new Error(await extractErrorMessage(response));
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export const api = {
  restaurarSesion: (): Promise<AuthResponse | null> => refreshSingleFlight(),

  login: async (payload: LoginPayload): Promise<AuthResponse> => {
    const data = await request<AuthResponse>(
      '/api/auth/login',
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
      { auth: false, includeCredentials: true }
    );
    authEpoch += 1;
    session = data;
    return data;
  },

  registrar: async (payload: RegisterPayload): Promise<AuthResponse> => {
    const data = await request<AuthResponse>(
      '/api/auth/register',
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
      { auth: false, includeCredentials: true }
    );
    authEpoch += 1;
    session = data;
    return data;
  },

  cambiarPassword: async (payload: CambiarPasswordPayload): Promise<void> => {
    await request<void>(
      '/api/auth/me/password',
      {
        method: 'PATCH',
        body: JSON.stringify(payload),
      },
      {
        auth: true,
        includeCredentials: true,
        refreshOnlyOnAuthEntryPoint: true,
      }
    );
    authEpoch += 1;
    session = null;
  },

  logout: async (): Promise<void> => {
    authEpoch += 1;
    session = null;
    const xsrf = await ensureCsrfToken();
    const response = await fetch(`${API_BASE}/api/auth/logout`, {
      method: 'POST',
      credentials: 'include',
      headers: xsrf ? { 'X-XSRF-TOKEN': xsrf } : undefined,
    });
    if (!response.ok) {
      throw new Error(await extractErrorMessage(response));
    }
  },

  listarEjercicios: () => request<Ejercicio[]>('/api/ejercicios'),
  listarRutinas: () => request<RutinaResumen[]>('/api/rutinas'),
  crearRutina: (nombre: string) =>
    request<RutinaResumen>('/api/rutinas', {
      method: 'POST',
      body: JSON.stringify({ nombre }),
    }),
  obtenerRutina: (id: number) => request<RutinaDetalle>(`/api/rutinas/${id}`),
  renombrarRutina: (id: number, nombre: string) =>
    request<RutinaResumen>(`/api/rutinas/${id}`, {
      method: 'PATCH',
      body: JSON.stringify({ nombre }),
    }),
  eliminarRutina: (id: number) =>
    request<void>(`/api/rutinas/${id}`, { method: 'DELETE' }),
  agregarEjercicioARutina: (rutinaId: number, payload: AgregarEjercicioPayload) =>
    request<RutinaEjercicio>(`/api/rutinas/${rutinaId}/ejercicios`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  actualizarEjercicioEnRutina: (
    rutinaId: number,
    itemId: number,
    payload: ActualizarEjercicioPayload
  ) =>
    request<RutinaEjercicio>(`/api/rutinas/${rutinaId}/ejercicios/${itemId}`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    }),
  quitarEjercicioDeRutina: (rutinaId: number, itemId: number) =>
    request<void>(`/api/rutinas/${rutinaId}/ejercicios/${itemId}`, {
      method: 'DELETE',
    }),
  crearEjercicio: (payload: CrearEjercicioPayload) =>
    request<Ejercicio>('/api/ejercicios', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
};
