import { useState, type FormEvent } from 'react';
import { api } from '../api';
import type { AuthResponse } from '../types';

type AuthMode = 'login' | 'register';

export interface AuthScreenProps {
  onAuthenticated: (session: AuthResponse) => void;
  aviso?: string | null;
  errorConexion?: string | null;
  onReintentarConexion?: () => void;
}

export function AuthScreen({
  onAuthenticated,
  aviso,
  errorConexion,
  onReintentarConexion,
}: AuthScreenProps) {
  const [mode, setMode] = useState<AuthMode>('login');
  const [nombre, setNombre] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function cambiarModo(nextMode: AuthMode) {
    setMode(nextMode);
    setError(null);
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (enviando) return;

    const emailLimpio = email.trim();
    if (!emailLimpio) {
      setError('Ingresá un email válido.');
      return;
    }

    if (mode === 'register') {
      const nombreLimpio = nombre.trim();
      if (!nombreLimpio) {
        setError('Ingresá tu nombre.');
        return;
      }
      if (password.length < 8) {
        setError('La contraseña debe tener al menos 8 caracteres.');
        return;
      }
    } else if (!password) {
      setError('Ingresá tu contraseña.');
      return;
    }

    setError(null);
    setEnviando(true);
    try {
      const session =
        mode === 'login'
          ? await api.login({ email: emailLimpio, password })
          : await api.registrar({
              email: emailLimpio,
              nombre: nombre.trim(),
              password,
            });
      setPassword('');
      onAuthenticated(session);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : mode === 'login'
            ? 'No se pudo iniciar sesión.'
            : 'No se pudo crear la cuenta.'
      );
    } finally {
      setEnviando(false);
    }
  }

  return (
    <section className="auth-card" aria-label="Acceso a la cuenta">
      {aviso && (
        <p className="banner-info" role="status">
          {aviso}
        </p>
      )}

      {errorConexion && (
        <div className="banner-error" role="alert">
          <span>{errorConexion}</span>
          {onReintentarConexion && (
            <button type="button" className="btn-secondary" onClick={onReintentarConexion}>
              Reintentar
            </button>
          )}
        </div>
      )}

      <div className="auth-tabs" role="tablist" aria-label="Tipo de acceso">
        <button
          type="button"
          role="tab"
          aria-selected={mode === 'login'}
          className={mode === 'login' ? 'auth-tab active' : 'auth-tab'}
          onClick={() => cambiarModo('login')}
        >
          Iniciar sesión
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={mode === 'register'}
          className={mode === 'register' ? 'auth-tab active' : 'auth-tab'}
          onClick={() => cambiarModo('register')}
        >
          Crear cuenta
        </button>
      </div>

      <form className="auth-form" onSubmit={handleSubmit}>
        {mode === 'register' && (
          <div className="form-field">
            <label htmlFor="auth-nombre">Nombre</label>
            <input
              id="auth-nombre"
              name="nombre"
              type="text"
              required
              maxLength={120}
              autoComplete="name"
              placeholder="Tu nombre"
              value={nombre}
              onChange={(event) => setNombre(event.target.value)}
            />
          </div>
        )}

        <div className="form-field">
          <label htmlFor="auth-email">Email</label>
          <input
            id="auth-email"
            name="email"
            type="email"
            required
            maxLength={160}
            autoComplete="email"
            placeholder="tu@correo.com"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />
        </div>

        <div className="form-field">
          <label htmlFor="auth-password">Contraseña</label>
          <input
            id="auth-password"
            name="password"
            type="password"
            required
            minLength={mode === 'register' ? 8 : undefined}
            maxLength={72}
            autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
            placeholder={mode === 'login' ? 'Tu contraseña' : 'Mínimo 8 caracteres'}
            value={password}
            onChange={(event) => setPassword(event.target.value)}
          />
          {mode === 'register' && <span className="auth-hint">Mínimo 8 caracteres.</span>}
        </div>

        {error && (
          <p className="feedback-error" role="alert">
            {error}
          </p>
        )}

        <button type="submit" className="btn-primary" disabled={enviando}>
          {enviando
            ? mode === 'login'
              ? 'Ingresando...'
              : 'Creando cuenta...'
            : mode === 'login'
              ? 'Iniciar sesión'
              : 'Crear cuenta'}
        </button>
      </form>
    </section>
  );
}
