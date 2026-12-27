import { useState, type FormEvent } from 'react';
import type { CambiarPasswordPayload } from '../types';

export interface CambiarPasswordPanelProps {
  onCambiarPassword: (payload: CambiarPasswordPayload) => Promise<void>;
  onCerrar: () => void;
}

export function CambiarPasswordPanel({
  onCambiarPassword,
  onCerrar,
}: CambiarPasswordPanelProps) {
  const [passwordActual, setPasswordActual] = useState('');
  const [passwordNueva, setPasswordNueva] = useState('');
  const [confirmacion, setConfirmacion] = useState('');
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (guardando) return;

    if (passwordNueva.length < 8) {
      setError('La nueva contraseña debe tener al menos 8 caracteres.');
      return;
    }

    if (passwordNueva !== confirmacion) {
      setError('Las nuevas contraseñas no coinciden.');
      return;
    }

    setError(null);
    setGuardando(true);
    try {
      await onCambiarPassword({ passwordActual, passwordNueva });
      setPasswordActual('');
      setPasswordNueva('');
      setConfirmacion('');
    } catch (err) {
      setError(
        err instanceof Error ? err.message : 'No se pudo actualizar la contraseña.'
      );
    } finally {
      setGuardando(false);
    }
  }

  return (
    <section className="password-panel" aria-label="Cambiar contraseña">
      <h2>Cambiar contraseña</h2>
      <form className="auth-form" onSubmit={handleSubmit}>
        <div className="form-field">
          <label htmlFor="pwd-actual">Contraseña actual</label>
          <input
            id="pwd-actual"
            name="passwordActual"
            type="password"
            required
            maxLength={72}
            autoComplete="current-password"
            value={passwordActual}
            onChange={(event) => setPasswordActual(event.target.value)}
          />
        </div>

        <div className="form-field">
          <label htmlFor="pwd-nueva">Nueva contraseña</label>
          <input
            id="pwd-nueva"
            name="passwordNueva"
            type="password"
            required
            minLength={8}
            maxLength={72}
            autoComplete="new-password"
            value={passwordNueva}
            onChange={(event) => setPasswordNueva(event.target.value)}
          />
        </div>

        <div className="form-field">
          <label htmlFor="pwd-confirmar">Confirmar nueva contraseña</label>
          <input
            id="pwd-confirmar"
            name="confirmacion"
            type="password"
            required
            minLength={8}
            maxLength={72}
            autoComplete="new-password"
            value={confirmacion}
            onChange={(event) => setConfirmacion(event.target.value)}
          />
        </div>

        {error && (
          <p className="feedback-error" role="alert">
            {error}
          </p>
        )}

        <div className="password-panel-actions">
          <button type="button" className="btn-secondary" onClick={onCerrar} disabled={guardando}>
            Cancelar
          </button>
          <button type="submit" className="btn-primary" disabled={guardando}>
            {guardando ? 'Guardando...' : 'Guardar contraseña'}
          </button>
        </div>
      </form>
    </section>
  );
}
