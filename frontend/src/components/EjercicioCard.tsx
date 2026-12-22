import { useEffect, useRef, useState, type FormEvent } from 'react';
import type { ActualizarEjercicioPayload, RutinaEjercicio } from '../types';
import { EjercicioMedia } from './EjercicioMedia';

interface EjercicioCardProps {
  item: RutinaEjercicio;
  onGuardar: (itemId: number, payload: ActualizarEjercicioPayload) => Promise<void>;
  onQuitar: (itemId: number) => Promise<void>;
}

export function EjercicioCard({ item, onGuardar, onQuitar }: EjercicioCardProps) {
  const [series, setSeries] = useState(String(item.series));
  const [repeticiones, setRepeticiones] = useState(String(item.repeticiones));
  const [pesoKg, setPesoKg] = useState(item.pesoKg !== null ? String(item.pesoKg) : '');
  const [descansoSegundos, setDescansoSegundos] = useState(
    item.descansoSegundos !== null ? String(item.descansoSegundos) : ''
  );
  const [notas, setNotas] = useState(item.notas ?? '');
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [guardadoOk, setGuardadoOk] = useState(false);

  const editadoDesdeEnvio = useRef(false);

  function marcarEdicion() {
    editadoDesdeEnvio.current = true;
    setGuardadoOk(false);
  }

  useEffect(() => {
    if (editadoDesdeEnvio.current) return;
    setSeries(String(item.series));
    setRepeticiones(String(item.repeticiones));
    setPesoKg(item.pesoKg !== null ? String(item.pesoKg) : '');
    setDescansoSegundos(item.descansoSegundos !== null ? String(item.descansoSegundos) : '');
    setNotas(item.notas ?? '');
  }, [item]);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setGuardadoOk(false);
    editadoDesdeEnvio.current = false;
    setGuardando(true);

    const payload: ActualizarEjercicioPayload = {
      series: Number(series),
      repeticiones: Number(repeticiones),
      pesoKg: pesoKg.trim() === '' ? null : Number(pesoKg),
      descansoSegundos: descansoSegundos.trim() === '' ? null : Number(descansoSegundos),
      notas: notas.trim() === '' ? null : notas.trim(),
    };

    try {
      await onGuardar(item.id, payload);
      setGuardadoOk(!editadoDesdeEnvio.current);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : 'No se pudo guardar. Revisá tu conexión y volvé a intentar.'
      );
    } finally {
      setGuardando(false);
    }
  }

  return (
    <article className="exercise-card" aria-label={item.ejercicioNombre}>
      <EjercicioMedia
        nombre={item.ejercicioNombre}
        medioUrl={item.medioUrl}
        medioTipo={item.medioTipo}
      />

      <form className="exercise-form" onChange={marcarEdicion} onSubmit={handleSubmit}>
        <div className="exercise-header">
          <h3>
            {item.posicion}. {item.ejercicioNombre}
          </h3>
          <button
            type="button"
            className="btn-danger-ghost"
            onClick={() => void onQuitar(item.id)}
          >
            Quitar
          </button>
        </div>

        <div className="field-grid">
          <label>
            Series
            <input
              type="number"
              min={1}
              required
              value={series}
              onChange={(e) => setSeries(e.target.value)}
            />
          </label>
          <label>
            Repeticiones
            <input
              type="number"
              min={1}
              required
              value={repeticiones}
              onChange={(e) => setRepeticiones(e.target.value)}
            />
          </label>
          <label>
            Peso (kg)
            <input
              type="number"
              min={0}
              step="0.5"
              placeholder="Opcional"
              value={pesoKg}
              onChange={(e) => setPesoKg(e.target.value)}
            />
          </label>
          <label>
            Descanso (seg)
            <input
              type="number"
              min={0}
              placeholder="Opcional"
              value={descansoSegundos}
              onChange={(e) => setDescansoSegundos(e.target.value)}
            />
          </label>
        </div>

        <label className="notes-field">
          Notas
          <input
            type="text"
            maxLength={500}
            placeholder="Técnica, tempo o recordatorio"
            value={notas}
            onChange={(e) => setNotas(e.target.value)}
          />
        </label>

        {error && (
          <p className="feedback-error" role="alert">
            {error} — Tus cambios siguen en pantalla para reintentar.
          </p>
        )}
        {guardadoOk && !error && (
          <p className="feedback-ok" role="status">
            Cambios guardados.
          </p>
        )}

        <div className="card-actions">
          <button type="submit" className="btn-primary" disabled={guardando}>
            {guardando ? 'Guardando...' : error ? 'Reintentar' : 'Guardar cambios'}
          </button>
        </div>
      </form>
    </article>
  );
}
