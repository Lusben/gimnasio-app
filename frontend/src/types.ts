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



