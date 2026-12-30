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
const AUTH_COOKIE_LOCK = 'gimnasio:auth-cookie';
const AUTH_SESSION_CHANNEL = 'gimnasio:auth-session';
const AUTH_COOKIE_TIMEOUT_MS = 8_000;
const AUTH_MUTATION_PENDING = 'Esperá a que termine la operación de cuenta en curso.';

interface ProblemDetail {
  detail?: string;
  errors?: string[];
}

interface RequestOptions {
  auth?: boolean;
  includeCredentials?: boolean;
  refreshOnlyOnAuthEntryPoint?: boolean;
  lockCookieResponse?: boolean;
  retried?: boolean;
}

// Keep the Access JWT strictly in memory (never localStorage, sessionStorage, or IndexedDB).
let session: AuthResponse | null = null;
let refreshInFlight: Promise<AuthResponse | null> | null = null;
let refreshInFlightEpoch: number | null = null;
let authEpoch = 0;
let localCookieQueue: Promise<void> | null = null;
let authMutation: 'password' | 'logout' | null = null;
let authChannel: BroadcastChannel | null = null;
let logoutSuperseded = false;
let failedLogoutSessionId: string | null = null;
let onSessionExpiredHandler: (() => void) | null = null;
let onExternalSessionStartedHandler: (() => void) | null = null;

function ensureAuthChannel(): BroadcastChannel | null {
  if (typeof BroadcastChannel === 'undefined') {
    return null;
  }
  if (!authChannel) {
    authChannel = new BroadcastChannel(AUTH_SESSION_CHANNEL);
    authChannel.onmessage = (event: MessageEvent<{ type?: string }>) => {
      if (event.data?.type === 'session-replaced') {
        logoutSuperseded = true;
        onExternalSessionStartedHandler?.();
      }
    };
  }
  return authChannel;
}

function notifySessionReplaced(): void {
  try {
    ensureAuthChannel()?.postMessage({ type: 'session-replaced' });
  } catch {
    // Ignore channel errors on unsupported or closed environments.
  }
}

export function setOnSessionExpired(handler: (() => void) | null): void {
  onSessionExpiredHandler = handler;
}

export function setOnExternalSessionStarted(handler: (() => void) | null): void {
  onExternalSessionStartedHandler = handler;
  if (handler) {
    ensureAuthChannel();
  }
}

export function resetAuthStateForTests(): void {
  authChannel?.close();
  authChannel = null;
  session = null;
  refreshInFlight = null;
  refreshInFlightEpoch = null;
  authEpoch = 0;
  localCookieQueue = null;
  authMutation = null;
  logoutSuperseded = false;
  failedLogoutSessionId = null;
  onSessionExpiredHandler = null;
  onExternalSessionStartedHandler = null;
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

function throwIfAborted(signal: AbortSignal): void {
  if (signal.aborted) throw signal.reason ?? new Error('Se canceló la operación de sesión.');
}

function serializeCookieInTab<T>(run: () => Promise<T>): Promise<T> {
  const operation = localCookieQueue ? localCookieQueue.then(run) : run();
  const tail = operation.then(() => {}, () => {});
  localCookieQueue = tail;
  void tail.then(() => {
    if (localCookieQueue === tail) localCookieQueue = null;
  });
  return operation;
}

async function withAuthCookieLock<T>(
  timeoutMessage: string,
  work: (signal: AbortSignal) => Promise<T>,
): Promise<T> {
  const controller = new AbortController();
  const { signal } = controller;
  let timer: ReturnType<typeof setTimeout> | undefined;
  const deadline = new Promise<never>((_, reject) => {
    timer = setTimeout(() => {
      const error = new Error(timeoutMessage);
      reject(error);
      controller.abort(error);
    }, AUTH_COOKIE_TIMEOUT_MS);
  });

  const run = () => {
    throwIfAborted(signal);
    return Promise.race([deadline, work(signal)]);
  };
  try {
    const locks = globalThis.navigator?.locks;
    const operation = locks
      ? locks.request(AUTH_COOKIE_LOCK, { signal }, run)
      : serializeCookieInTab(run);
    // One deadline covers the lock queue and network, even if a promise ignores abort.
    return await Promise.race([deadline, operation]);
  } finally {
    clearTimeout(timer);
  }
}

async function ensureCsrfToken(signal: AbortSignal): Promise<string | null> {
  throwIfAborted(signal);
  const existing = readCookie('XSRF-TOKEN');
  if (existing) {
    return existing;
  }

  const response = await fetch(`${API_BASE}/api/auth/csrf`, {
    method: 'GET',
    credentials: 'include',
    signal,
  });
  if (!response.ok) {
    throw new Error(await extractErrorMessage(response));
  }
  return readCookie('XSRF-TOKEN');
}

function requireSessionId(data: AuthResponse): void {
  if (typeof data?.sessionId !== 'string' || !/^[\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12}$/i.test(data.sessionId)) {
    throw new Error('Respuesta incompatible: falta un sessionId válido. La sesión del servidor podría seguir activa.');
  }
}

async function doRefresh(epochAtStart: number, signal: AbortSignal): Promise<AuthResponse | null> {
  if (epochAtStart !== authEpoch) return null;
  const xsrf = await ensureCsrfToken(signal);
  throwIfAborted(signal);
  if (epochAtStart !== authEpoch) return null;
  const response = await fetch(`${API_BASE}/api/auth/refresh`, {
    method: 'POST',
    credentials: 'include',
    headers: xsrf ? { 'X-XSRF-TOKEN': xsrf } : undefined,
    signal,
  });

  throwIfAborted(signal);
  if (epochAtStart !== authEpoch) return null;
  if (response.status === 401 || response.status === 403) {
    // Drain the unused error body without holding the auth lock or changing the session result.
    void response.arrayBuffer().catch(() => {});
    session = null;
    return null;
  }

  if (!response.ok) {
    throw new Error(await extractErrorMessage(response));
  }

  const data = (await response.json()) as AuthResponse;
  throwIfAborted(signal);
  // Discard refresh responses if login, logout, or password change happened while in flight.
  if (epochAtStart !== authEpoch) {
    return null;
  }

  requireSessionId(data);
  if (session && (data.usuario?.id !== session.usuario.id || data.sessionId !== session.sessionId)) {
    return null;
  }
  // A replacement notice predating this restoration belongs to the previous session.
  if (!session) logoutSuperseded = false;
  session = data;
  return data;
}

function refreshSingleFlight(): Promise<AuthResponse | null> {
  if (authMutation === 'logout' || failedLogoutSessionId) return Promise.resolve(null);
  if (refreshInFlight && refreshInFlightEpoch === authEpoch) {
    return refreshInFlight;
  }
  const epochAtStart = authEpoch;
  const currentPromise = withAuthCookieLock(
    'Se agotó el tiempo para verificar la sesión. Volvé a intentar.',
    (signal) => doRefresh(epochAtStart, signal),
  ).finally(() => {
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
    lockCookieResponse = false,
    retried = false,
  } = options;
  const epochAtStart = authEpoch;

  async function attempt(signal = init.signal): Promise<{ data: T } | null> {
    // A queued PATCH must not use credentials from a login that ran ahead of it.
    if (lockCookieResponse && epochAtStart !== authEpoch) {
      throw new Error(SESSION_EXPIRED_MESSAGE);
    }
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
      signal,
      credentials: includeCredentials ? 'include' : init.credentials,
    });
    if (signal) throwIfAborted(signal);

    if (response.status === 401 && auth) {
      if (epochAtStart !== authEpoch) throw new Error(SESSION_EXPIRED_MESSAGE);
      if (refreshOnlyOnAuthEntryPoint) {
        const problem = await readProblemDetail(response);
        if (problem?.detail !== AUTH_ENTRY_POINT_ERROR) {
          throw new Error(problem?.detail || 'Credenciales inválidas');
        }
      }
      return null;
    }

    if (!response.ok) throw new Error(await extractErrorMessage(response));
    return { data: response.status === 204 ? undefined as T : (await response.json()) as T };
  }

  const result = lockCookieResponse
    ? await withAuthCookieLock('Se agotó el tiempo para actualizar la contraseña. Volvé a intentar.', attempt)
    : await attempt();
  if (result) return result.data;

  // The PATCH attempt has released the cookie lock. Refresh and any retry acquire it separately.
  if (!retried && session && epochAtStart === authEpoch) {
    const refreshed = await refreshSingleFlight();
    if (refreshed?.accessToken && epochAtStart === authEpoch) {
      return request<T>(path, init, { ...options, retried: true });
    }
  }
  return handleExpiredSession(epochAtStart);
}

function entrar(path: string, payload: LoginPayload | RegisterPayload, timeoutMessage: string): Promise<AuthResponse> {
  return withAuthCookieLock(timeoutMessage, async (signal) => {
    const data = await request<AuthResponse>(
      path,
      { method: 'POST', body: JSON.stringify(payload), signal },
      { auth: false, includeCredentials: true },
    );
    throwIfAborted(signal);
    requireSessionId(data);
    authEpoch += 1;
    session = data;
    logoutSuperseded = false;
    failedLogoutSessionId = null;
    notifySessionReplaced();
    return data;
  });
}

export const api = {
  restaurarSesion: (): Promise<AuthResponse | null> => refreshSingleFlight(),

  login: (payload: LoginPayload): Promise<AuthResponse> =>
    entrar('/api/auth/login', payload, 'Se agotó el tiempo para iniciar sesión. Volvé a intentar.'),

  registrar: (payload: RegisterPayload): Promise<AuthResponse> =>
    entrar('/api/auth/register', payload, 'Se agotó el tiempo para crear la cuenta. Volvé a intentar.'),

  cambiarPassword: async (payload: CambiarPasswordPayload): Promise<void> => {
    if (authMutation) throw new Error(AUTH_MUTATION_PENDING);
    authMutation = 'password';
    const epochAtStart = authEpoch;
    try {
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
          lockCookieResponse: true,
        }
      );
      if (epochAtStart === authEpoch) {
        authEpoch += 1;
        session = null;
      }
    } finally {
      authMutation = null;
    }
  },

  logout: async (): Promise<void> => {
    if (authMutation) throw new Error(AUTH_MUTATION_PENDING);
    const retry = failedLogoutSessionId !== null;
    // Replacement notices carry no identity and may predate the current login.
    // Only the server can decide whether a first logout matches the cookie.
    if (!retry) logoutSuperseded = false;
    let targetSessionId = failedLogoutSessionId ?? session?.sessionId;
    authMutation = 'logout';
    let logoutEpoch = ++authEpoch;
    session = null;
    try {
      await withAuthCookieLock(
        'Se agotó el tiempo para cerrar la sesión. Volvé a intentar.',
        async (signal) => {
          if (logoutEpoch !== authEpoch) {
            // A login ahead of us may have installed a Bearer after the immediate clear.
            // A stale retry must not clear that new login or change its target.
            if (retry) return;
            targetSessionId = session?.sessionId;
            logoutEpoch = ++authEpoch;
            session = null;
          }
          // Never fall back to cookie-only logout. The server checks this binding even
          // when another tab's replacement notification is absent or arrives late.
          if (!targetSessionId || (retry && logoutSuperseded)) return;
          const xsrf = await ensureCsrfToken(signal);
          throwIfAborted(signal);
          if (retry && logoutSuperseded) return;
          const response = await fetch(`${API_BASE}/api/auth/logout`, {
            method: 'POST',
            credentials: 'include',
            headers: {
              'Content-Type': 'application/json',
              ...(xsrf ? { 'X-XSRF-TOKEN': xsrf } : {}),
            },
            body: JSON.stringify({ sessionId: targetSessionId }),
            signal,
          });
          if (!response.ok) throw new Error(await extractErrorMessage(response));
        },
      );
      if (logoutEpoch === authEpoch) failedLogoutSessionId = null;
    } catch (error) {
      if (logoutEpoch === authEpoch) {
        failedLogoutSessionId = logoutSuperseded ? null : targetSessionId ?? null;
      }
      throw error;
    } finally {
      authMutation = null;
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
