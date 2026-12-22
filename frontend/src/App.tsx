import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { api } from './api';
import { CrearEjercicioForm } from './components/CrearEjercicioForm';
import { EjercicioCard } from './components/EjercicioCard';
import type {
  ActualizarEjercicioPayload,
  CrearEjercicioPayload,
  Ejercicio,
  RutinaDetalle,
  RutinaResumen,
} from './types';

export function App() {
  const [rutinas, setRutinas] = useState<RutinaResumen[]>([]);
  const [ejercicios, setEjercicios] = useState<Ejercicio[]>([]);
  const [rutinaActiva, setRutinaActiva] = useState<RutinaDetalle | null>(null);
  const [cargando, setCargando] = useState(true);
  const [errorGlobal, setErrorGlobal] = useState<string | null>(null);

  const [nuevaRutina, setNuevaRutina] = useState('');
  const [nombreEdicion, setNombreEdicion] = useState('');

  const [ejercicioId, setEjercicioId] = useState('');
  const [series, setSeries] = useState('3');
  const [repeticiones, setRepeticiones] = useState('10');
  const [pesoKg, setPesoKg] = useState('');
  const [descansoSegundos, setDescansoSegundos] = useState('');
  const [notas, setNotas] = useState('');

  const cargarDetalle = useCallback(async (id: number) => {
    const detalle = await api.obtenerRutina(id);
    setRutinaActiva(detalle);
    setNombreEdicion(detalle.nombre);
  }, []);

  const cargarInicial = useCallback(async () => {
    setCargando(true);
    setErrorGlobal(null);
    try {
      const [listaRutinas, listaEjercicios] = await Promise.all([
        api.listarRutinas(),
        api.listarEjercicios(),
      ]);
      setRutinas(listaRutinas);
      setEjercicios(listaEjercicios);
      if (listaEjercicios.length > 0) {
        setEjercicioId(String(listaEjercicios[0].id));
      }
      if (listaRutinas.length > 0) {
        await cargarDetalle(listaRutinas[0].id);
      } else {
        setRutinaActiva(null);
      }
    } catch (err) {
      setErrorGlobal(err instanceof Error ? err.message : 'No se pudo conectar con el servidor.');
    } finally {
      setCargando(false);
    }
  }, [cargarDetalle]);

  useEffect(() => {
    void cargarInicial();
  }, [cargarInicial]);

  async function handleCrearRutina(event: FormEvent) {
    event.preventDefault();
    if (!nuevaRutina.trim()) return;
    setErrorGlobal(null);
    try {
      const creada = await api.crearRutina(nuevaRutina.trim());
      setRutinas((prev) => [...prev, creada]);
      setNuevaRutina('');
      await cargarDetalle(creada.id);
    } catch (err) {
      setErrorGlobal(err instanceof Error ? err.message : 'Error al crear la rutina.');
    }
  }

  async function handleRenombrarRutina(event: FormEvent) {
    event.preventDefault();
    if (!rutinaActiva || !nombreEdicion.trim()) return;
    setErrorGlobal(null);
    try {
      const actualizada = await api.renombrarRutina(rutinaActiva.id, nombreEdicion.trim());
      setRutinas((prev) => prev.map((r) => (r.id === actualizada.id ? actualizada : r)));
      setRutinaActiva((prev) => (prev ? { ...prev, nombre: actualizada.nombre } : null));
    } catch (err) {
      setErrorGlobal(err instanceof Error ? err.message : 'Error al renombrar la rutina.');
    }
  }

  async function handleEliminarRutina() {
    if (!rutinaActiva) return;
    setErrorGlobal(null);
    try {
      await api.eliminarRutina(rutinaActiva.id);
      const restantes = rutinas.filter((r) => r.id !== rutinaActiva.id);
      setRutinas(restantes);
      if (restantes.length > 0) {
        await cargarDetalle(restantes[0].id);
      } else {
        setRutinaActiva(null);
      }
    } catch (err) {
      setErrorGlobal(err instanceof Error ? err.message : 'Error al eliminar la rutina.');
    }
  }

  async function handleCrearEjercicio(payload: CrearEjercicioPayload) {
    const creado = await api.crearEjercicio(payload);
    setEjercicios((prev) => [...prev, creado]);
    setEjercicioId(String(creado.id));
  }

  async function handleAgregarEjercicio(event: FormEvent) {
    event.preventDefault();
    if (!rutinaActiva || !ejercicioId) return;
    setErrorGlobal(null);
    const siguientePosicion =
      rutinaActiva.ejercicios.reduce((max, item) => Math.max(max, item.posicion), 0) + 1;

    try {
      const item = await api.agregarEjercicioARutina(rutinaActiva.id, {
        ejercicioId: Number(ejercicioId),
        posicion: siguientePosicion,
        series: Number(series),
        repeticiones: Number(repeticiones),
        pesoKg: pesoKg.trim() === '' ? null : Number(pesoKg),
        descansoSegundos: descansoSegundos.trim() === '' ? null : Number(descansoSegundos),
        notas: notas.trim() === '' ? null : notas.trim(),
      });
      setRutinaActiva((prev) =>
        prev ? { ...prev, ejercicios: [...prev.ejercicios, item] } : null
      );
      setPesoKg('');
      setDescansoSegundos('');
      setNotas('');
    } catch (err) {
      setErrorGlobal(err instanceof Error ? err.message : 'Error al agregar el ejercicio.');
    }
  }

  async function handleGuardarItem(itemId: number, payload: ActualizarEjercicioPayload) {
    if (!rutinaActiva) return;
    const actualizado = await api.actualizarEjercicioEnRutina(rutinaActiva.id, itemId, payload);
    setRutinaActiva((prev) =>
      prev
        ? {
            ...prev,
            ejercicios: prev.ejercicios.map((i) => (i.id === itemId ? actualizado : i)),
          }
        : null
    );
  }

  async function handleQuitarItem(itemId: number) {
    if (!rutinaActiva) return;
    setErrorGlobal(null);
    try {
      await api.quitarEjercicioDeRutina(rutinaActiva.id, itemId);
      setRutinaActiva((prev) =>
        prev
          ? { ...prev, ejercicios: prev.ejercicios.filter((i) => i.id !== itemId) }
          : null
      );
    } catch (err) {
      setErrorGlobal(err instanceof Error ? err.message : 'Error al quitar el ejercicio.');
    }
  }

  return (
    <div className="app-shell">
      <header className="app-header">
        <h1>Rutinas de Gimnasio</h1>
        <p>Administrá tus ejercicios, series y repeticiones desde celular o escritorio.</p>
      </header>

      {errorGlobal && (
        <div className="banner-error" role="alert">
          <span>{errorGlobal}</span>
          <button type="button" className="btn-secondary" onClick={() => void cargarInicial()}>
            Reintentar
          </button>
        </div>
      )}

      {cargando ? (
        <p className="loading-state">Cargando rutinas...</p>
      ) : (
        <div className="layout">
          <aside className="sidebar" aria-label="Lista de rutinas">
            <h2>Mis rutinas</h2>
            <form className="inline-form" onSubmit={handleCrearRutina}>
              <input
                type="text"
                placeholder="Nueva rutina (ej. Empuje A)"
                value={nuevaRutina}
                onChange={(e) => setNuevaRutina(e.target.value)}
                aria-label="Nombre de nueva rutina"
              />
              <button type="submit" className="btn-primary">
                Crear
              </button>
            </form>

            <ul className="routine-list">
              {rutinas.map((rutina) => (
                <li key={rutina.id}>
                  <button
                    type="button"
                    className={
                      rutinaActiva?.id === rutina.id ? 'routine-tab active' : 'routine-tab'
                    }
                    onClick={() => void cargarDetalle(rutina.id)}
                  >
                    {rutina.nombre}
                  </button>
                </li>
              ))}
              {rutinas.length === 0 && (
                <li className="empty-hint">Todavía no creaste ninguna rutina.</li>
              )}
            </ul>

            <section className="sidebar-section" aria-label="Crear ejercicio personalizado">
              <h2>Nuevo ejercicio</h2>
              <CrearEjercicioForm onCrear={handleCrearEjercicio} />
            </section>
          </aside>

          <main className="main-panel">
            {!rutinaActiva ? (
              <section className="empty-state">
                <h2>Empezá creando tu primera rutina</h2>
                <p>Usá el formulario de arriba para armar tu plan de entrenamiento.</p>
              </section>
            ) : (
              <>
                <section className="routine-toolbar">
                  <form className="inline-form" onSubmit={handleRenombrarRutina}>
                    <input
                      type="text"
                      value={nombreEdicion}
                      onChange={(e) => setNombreEdicion(e.target.value)}
                      aria-label="Nombre de rutina activa"
                    />
                    <button type="submit" className="btn-secondary">
                      Renombrar
                    </button>
                  </form>
                  <button
                    type="button"
                    className="btn-danger-ghost"
                    onClick={() => void handleEliminarRutina()}
                  >
                    Eliminar rutina
                  </button>
                </section>

                <section className="add-exercise-box">
                  <h2>Agregar ejercicio</h2>
                  <form className="add-exercise-form" onSubmit={handleAgregarEjercicio}>
                    <label>
                      Ejercicio
                      <select
                        value={ejercicioId}
                        onChange={(e) => setEjercicioId(e.target.value)}
                      >
                        {ejercicios.map((ej) => (
                          <option key={ej.id} value={ej.id}>
                            {ej.nombre}
                          </option>
                        ))}
                      </select>
                    </label>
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
                      Reps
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
                    <label className="notes-field">
                      Notas
                      <input
                        type="text"
                        placeholder="Opcional"
                        value={notas}
                        onChange={(e) => setNotas(e.target.value)}
                      />
                    </label>
                    <button type="submit" className="btn-primary">
                      Agregar a la rutina
                    </button>
                  </form>
                </section>

                <section className="exercise-list" aria-label="Ejercicios de la rutina">
                  {rutinaActiva.ejercicios.map((item) => (
                    <EjercicioCard
                      key={item.id}
                      item={item}
                      onGuardar={handleGuardarItem}
                      onQuitar={handleQuitarItem}
                    />
                  ))}
                  {rutinaActiva.ejercicios.length === 0 && (
                    <p className="empty-hint">
                      Esta rutina todavía no tiene ejercicios. Agregá uno arriba.
                    </p>
                  )}
                </section>
              </>
            )}
          </main>
        </div>
      )}
    </div>
  );
}
