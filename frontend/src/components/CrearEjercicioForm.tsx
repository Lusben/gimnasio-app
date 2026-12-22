import { useState, type FormEvent } from 'react';
import type { CrearEjercicioPayload, MedioTipo } from '../types';

export interface CrearEjercicioFormProps {
  onCrear: (payload: CrearEjercicioPayload) => Promise<void>;
}

export function CrearEjercicioForm({ onCrear }: CrearEjercicioFormProps) {
  const [nombre, setNombre] = useState('');
  const [medioUrl, setMedioUrl] = useState('');
  const [medioTipo, setMedioTipo] = useState<'' | MedioTipo>('');
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [creadoOk, setCreadoOk] = useState(false);

  const sinUrl = medioUrl.trim() === '';

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const nombreLimpio = nombre.trim();
    if (!nombreLimpio) {
      setCreadoOk(false);
      setError('Ingresá un nombre válido para el ejercicio.');
      return;
    }

    setError(null);
    setCreadoOk(false);
    setGuardando(true);

    const urlLimpia = medioUrl.trim();
    const payload: CrearEjercicioPayload = {
      nombre: nombreLimpio,
      medioUrl: urlLimpia === '' ? null : urlLimpia,
      medioTipo: urlLimpia === '' || medioTipo === '' ? null : medioTipo,
    };

    try {
      await onCrear(payload);
      setNombre('');
      setMedioUrl('');
      setMedioTipo('');
      setCreadoOk(true);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : 'No se pudo crear el ejercicio. Revisá tu conexión y volvé a intentar.'
      );
    } finally {
      setGuardando(false);
    }
  }

  return (
    <form className="custom-exercise-form" onSubmit={handleSubmit}>
      <div className="form-field">
        <label htmlFor="nuevo-ejercicio-nombre">Nombre</label>
        <input
          id="nuevo-ejercicio-nombre"
          name="nombre"
          type="text"
          required
          maxLength={120}
          placeholder="Ej. Sentadilla búlgara"
          value={nombre}
          onChange={(event) => setNombre(event.target.value)}
        />
      </div>

      <div className="form-field">
        <label htmlFor="nuevo-ejercicio-medio-url">URL del medio</label>
        <input
          id="nuevo-ejercicio-medio-url"
          name="medioUrl"
          type="url"
          maxLength={500}
          placeholder="https://... (opcional)"
          value={medioUrl}
          onChange={(event) => {
            const nextUrl = event.target.value;
            setMedioUrl(nextUrl);
            if (nextUrl.trim() === '') {
              setMedioTipo('');
            }
          }}
        />
      </div>

      <div className="form-field">
        <label htmlFor="nuevo-ejercicio-medio-tipo">Tipo de medio</label>
        <select
          id="nuevo-ejercicio-medio-tipo"
          name="medioTipo"
          disabled={sinUrl || guardando}
          value={medioTipo}
          onChange={(event) => setMedioTipo(event.target.value as '' | MedioTipo)}
        >
          <option value="">Sin tipo</option>
          <option value="GIF">GIF</option>
          <option value="VIDEO">VIDEO</option>
          <option value="IMAGEN">IMAGEN</option>
        </select>
      </div>

      {error && (
        <p className="feedback-error" role="alert">
          {error}
        </p>
      )}
      {creadoOk && !error && (
        <p className="feedback-ok" role="status">
          Ejercicio creado.
        </p>
      )}

      <button type="submit" className="btn-primary" disabled={guardando}>
        {guardando ? 'Creando...' : error ? 'Reintentar' : 'Crear ejercicio'}
      </button>
    </form>
  );
}
