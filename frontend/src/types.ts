export type MedioTipo = 'GIF' | 'VIDEO' | 'IMAGEN';

export interface Ejercicio {
  id: number;
  nombre: string;
  medioUrl: string | null;
  medioTipo: MedioTipo | null;
  catalogo: boolean;
}

export interface RutinaResumen {
  id: number;
  nombre: string;
}

export interface RutinaEjercicio {
  id: number;
  ejercicioId: number;
  ejercicioNombre: string;
  medioUrl: string | null;
  medioTipo: MedioTipo | null;
  posicion: number;
  series: number;
  repeticiones: number;
  pesoKg: number | null;
  descansoSegundos: number | null;
  notas: string | null;
}

export interface RutinaDetalle {
  id: number;
  nombre: string;
  ejercicios: RutinaEjercicio[];
}

export interface AgregarEjercicioPayload {
  ejercicioId: number;
  posicion: number;
  series: number;
  repeticiones: number;
  pesoKg: number | null;
  descansoSegundos: number | null;
  notas: string | null;
}

export interface ActualizarEjercicioPayload {
  series?: number;
  repeticiones?: number;
  pesoKg?: number | null;
  descansoSegundos?: number | null;
  notas?: string | null;
}

export interface CrearEjercicioPayload {
  nombre: string;
  medioUrl: string | null;
  medioTipo: MedioTipo | null;
}

export type Rol = 'USER' | 'ADMIN';

export interface Usuario {
  id: number;
  email: string;
  nombre: string;
  rol: Rol;
}

export interface AuthResponse {
  accessToken: string;
  sessionId: string;
  tokenType: string;
  expiresInSeconds: number;
  usuario: Usuario;
}

export interface LoginPayload {
  email: string;
  password: string;
}

export interface RegisterPayload {
  email: string;
  nombre: string;
  password: string;
}

export interface CambiarPasswordPayload {
  passwordActual: string;
  passwordNueva: string;
}




