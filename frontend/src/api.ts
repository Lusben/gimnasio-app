import type {
  ActualizarEjercicioPayload,
  AgregarEjercicioPayload,
  CrearEjercicioPayload,
  Ejercicio,
  RutinaDetalle,
  RutinaEjercicio,
  RutinaResumen,
} from './types';

const API_BASE = import.meta.env.VITE_API_URL ?? '';

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    headers: { 'Content-Type': 'application/json', ...(init?.headers ?? {}) },
    ...init,
  });

  if (!response.ok) {
    let message = `Error HTTP ${response.status}`;
    try {
      const problem = (await response.json()) as { detail?: string; errors?: string[] };
      if (problem.errors?.length) {
        message = problem.errors.join('. ');
      } else if (problem.detail) {
        message = problem.detail;
      }
    } catch {
      // keep default HTTP message
    }
    throw new Error(message);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export const api = {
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
