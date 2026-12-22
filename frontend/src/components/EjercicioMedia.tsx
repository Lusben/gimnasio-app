import { useEffect, useState } from 'react';
import type { MedioTipo } from '../types';

interface EjercicioMediaProps {
  nombre: string;
  medioUrl: string | null;
  medioTipo: MedioTipo | null;
}

function usePrefersReducedMotion(): boolean {
  const [reduced, setReduced] = useState(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
      return false;
    }
    return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  });

  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
      return;
    }
    const query = window.matchMedia('(prefers-reduced-motion: reduce)');
    setReduced(query.matches);
    const handler = (event: MediaQueryListEvent) => setReduced(event.matches);
    query.addEventListener('change', handler);
    return () => query.removeEventListener('change', handler);
  }, []);

  return reduced;
}

export function EjercicioMedia({ nombre, medioUrl, medioTipo }: EjercicioMediaProps) {
  const prefersReducedMotion = usePrefersReducedMotion();
  const [loadFailed, setLoadFailed] = useState(false);
  const [mostrarAnimacion, setMostrarAnimacion] = useState(false);

  useEffect(() => {
    setLoadFailed(false);
    setMostrarAnimacion(false);
  }, [medioUrl, medioTipo]);

  if (!medioUrl || loadFailed) {
    return (
      <div className="media-placeholder" role="img" aria-label={`Sin demostración visual para ${nombre}`}>
        <span className="media-badge">Sin medio</span>
        <span className="media-placeholder-title">{nombre}</span>
      </div>
    );
  }

  if (medioTipo === 'VIDEO') {
    return (
      <div className="media-frame">
        <video
          src={medioUrl}
          controls
          playsInline
          muted
          autoPlay={false}
          onError={() => setLoadFailed(true)}
          aria-label={`Demostración en video de ${nombre}`}
        />
      </div>
    );
  }

  if (medioTipo === 'GIF' && prefersReducedMotion && !mostrarAnimacion) {
    return (
      <div className="media-placeholder">
        <span className="media-badge">Movimiento reducido</span>
        <button
          type="button"
          className="btn-secondary"
          onClick={() => setMostrarAnimacion(true)}
        >
          Ver animación
        </button>
      </div>
    );
  }

  return (
    <div className="media-frame">
      <img
        src={medioUrl}
        alt={`Demostración de ${nombre}`}
        loading="lazy"
        onError={() => setLoadFailed(true)}
      />
    </div>
  );
}
