import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { api, setOnExternalSessionStarted, setOnSessionExpired } from './api';
import { AuthScreen } from './components/AuthScreen';
import { CambiarPasswordPanel } from './components/CambiarPasswordPanel';
import { CrearEjercicioForm } from './components/CrearEjercicioForm';
import { EjercicioCard } from './components/EjercicioCard';
import type {
  ActualizarEjercicioPayload,
  AuthResponse,
  CambiarPasswordPayload,
  CrearEjercicioPayload,
  Ejercicio,
  RutinaDetalle,
  RutinaResumen,
  Usuario,
} from './types';

export function App() {
  const [usuario, setUsuario] = useState<Usuario | null>(null);
  const [verificandoSesion, setVerificandoSesion] = useState(true);
  const [avisoAuth, setAvisoAuth] = useState<string | null>(null);
  const [errorConexionAuth, setErrorConexionAuth] = useState<string | null>(null);
  const [mostrarCambioPassword, setMostrarCambioPassword] = useState(false);
  const [falloCierre, setFalloCierre] = useState(false);
  const estadoCierreRef = useRef<'fallido' | 'reemplazado' | null>(null);
  const [cerrandoSesion, setCerrandoSesion] = useState(false);
  const [cambiandoPassword, setCambiandoPassword] = useState(false);
  const authMutationRef = useRef<'password' | 'logout' | null>(null);

  const [rutinas, setRutinas] = useState<RutinaResumen[]>([]);
  const [ejercicios, setEjercicios] = useState<Ejercicio[]>([]);
  const [rutinaActiva, setRutinaActiva] = useState<RutinaDetalle | null>(null);
  const [cargando, setCargando] = useState(false);
  const [errorGlobal, setErrorGlobal] = useState<string | null>(null);
  const [accionReintento, setAccionReintento] = useState<(() => void) | null>(null);

  const [nuevaRutina, setNuevaRutina] = useState('');
  const [nombreEdicion, setNombreEdicion] = useState('');

  const [ejercicioId, setEjercicioId] = useState('');
  const [series, setSeries] = useState('3');
  const [repeticiones, setRepeticiones] = useState('10');
  const [pesoKg, setPesoKg] = useState('');
  const [descansoSegundos, setDescansoSegundos] = useState('');
  const [notas, setNotas] = useState('');

  const [creandoRutina, setCreandoRutina] = useState(false);
  const [renombrandoRutina, setRenombrandoRutina] = useState(false);
  const [eliminandoRutina, setEliminandoRutina] = useState(false);
  const [agregandoEjercicio, setAgregandoEjercicio] = useState(false);

  const detalleRequestIdRef = useRef(0);
  const rutinaSolicitadaRef = useRef<number | null>(null);
  const sessionEpochRef = useRef(0);
  const bootstrapIdRef = useRef(0);

  const limpiarEstadoUsuario = useCallback(() => {
    sessionEpochRef.current += 1;
    detalleRequestIdRef.current += 1;
    rutinaSolicitadaRef.current = null;
    setRutinas([]);
    setEjercicios([]);
    setRutinaActiva(null);
    setNuevaRutina('');
    setNombreEdicion('');
    setEjercicioId('');
    setSeries('3');
    setRepeticiones('10');
    setPesoKg('');
    setDescansoSegundos('');
    setNotas('');
    setCreandoRutina(false);
    setRenombrandoRutina(false);
    setEliminandoRutina(false);
    setAgregandoEjercicio(false);
    setErrorGlobal(null);
    setAccionReintento(null);
    setMostrarCambioPassword(false);
    setCargando(false);
  }, []);

  const cargarDetalle = useCallback(async (id: number) => {
    rutinaSolicitadaRef.current = id;
    const requestId = ++detalleRequestIdRef.current;
    setErrorGlobal(null);
    setAccionReintento(null);
    try {
      const detalle = await api.obtenerRutina(id);
      if (requestId !== detalleRequestIdRef.current) return;
      setRutinaActiva(detalle);
      setNombreEdicion(detalle.nombre);
    } catch (err) {
      if (requestId !== detalleRequestIdRef.current) return;
      setErrorGlobal(err instanceof Error ? err.message : 'No se pudo cargar la rutina.');
      setAccionReintento(() => () => void cargarDetalle(id));
    }
  }, []);

  const cargarInicial = useCallback(async () => {
    const requestId = ++detalleRequestIdRef.current;
    setCargando(true);
    setErrorGlobal(null);
    setAccionReintento(null);
    try {
      const [listaRutinas, listaEjercicios] = await Promise.all([
        api.listarRutinas(),
        api.listarEjercicios(),
      ]);
      if (requestId !== detalleRequestIdRef.current) return;
      setRutinas(listaRutinas);
      setEjercicios(listaEjercicios);
      if (listaEjercicios.length > 0) {
        setEjercicioId(String(listaEjercicios[0].id));
      }
      if (listaRutinas.length > 0) {
        rutinaSolicitadaRef.current = listaRutinas[0].id;
        const detalle = await api.obtenerRutina(listaRutinas[0].id);
        if (requestId !== detalleRequestIdRef.current) return;
        setRutinaActiva(detalle);
        setNombreEdicion(detalle.nombre);
      } else {
        setRutinaActiva(null);
        setNombreEdicion('');
      }
    } catch (err) {
      if (requestId !== detalleRequestIdRef.current) return;
      setErrorGlobal(err instanceof Error ? err.message : 'No se pudo conectar con el servidor.');
      setAccionReintento(() => () => void cargarInicial());
    } finally {
      if (requestId === detalleRequestIdRef.current) {
        setCargando(false);
      }
    }
  }, []);

  useEffect(() => {
    setOnSessionExpired(() => {
      limpiarEstadoUsuario();
      setUsuario(null);
      setAvisoAuth('Tu sesión expiró. Iniciá sesión nuevamente.');
    });
    setOnExternalSessionStarted(() => {
      if (authMutationRef.current === 'logout' || estadoCierreRef.current === 'fallido') {
        estadoCierreRef.current = 'reemplazado';
        setFalloCierre(false);
        setAvisoAuth('Otra pestaña inició una sesión nueva en este navegador.');
      }
    });
    return () => {
      setOnSessionExpired(null);
      setOnExternalSessionStarted(null);
    };
  }, [limpiarEstadoUsuario]);

  const verificarSesion = useCallback(async () => {
    const bootstrapId = ++bootstrapIdRef.current;
    setVerificandoSesion(true);
    setErrorConexionAuth(null);
    try {
      const session = await api.restaurarSesion();
      if (bootstrapId !== bootstrapIdRef.current) return;
      if (session) {
        setUsuario(session.usuario);
        await cargarInicial();
      } else {
        limpiarEstadoUsuario();
        setUsuario(null);
      }
    } catch (err) {
      if (bootstrapId !== bootstrapIdRef.current) return;
      limpiarEstadoUsuario();
      setUsuario(null);
      setErrorConexionAuth(
        err instanceof Error ? err.message : 'No se pudo conectar con el servidor.'
      );
    } finally {
      if (bootstrapId === bootstrapIdRef.current) {
        setVerificandoSesion(false);
      }
    }
  }, [cargarInicial, limpiarEstadoUsuario]);

  useEffect(() => {
    void verificarSesion();
    return () => {
      bootstrapIdRef.current += 1;
      sessionEpochRef.current += 1;
    };
  }, [verificarSesion]);

  function handleAuthenticated(session: AuthResponse) {
    bootstrapIdRef.current += 1;
    setVerificandoSesion(false);
    setAvisoAuth(null);
    setErrorConexionAuth(null);
    limpiarEstadoUsuario();
    setUsuario(session.usuario);
    void cargarInicial();
  }

  async function handleLogout() {
    if (authMutationRef.current || (!usuario && estadoCierreRef.current !== 'fallido')) return;
    authMutationRef.current = 'logout';
    estadoCierreRef.current = null;
    setCerrandoSesion(true);
    bootstrapIdRef.current += 1;
    setVerificandoSesion(false);
    limpiarEstadoUsuario();
    setUsuario(null);
    setAvisoAuth(null);
    try {
      await api.logout();
      setFalloCierre(false);
    } catch {
      if (estadoCierreRef.current !== 'reemplazado') {
        estadoCierreRef.current = 'fallido';
        setFalloCierre(true);
      }
    } finally {
      authMutationRef.current = null;
      setCerrandoSesion(false);
    }
  }

  async function handleCambiarPassword(payload: CambiarPasswordPayload) {
    if (authMutationRef.current) throw new Error('Esperá a que termine la operación de cuenta en curso.');
    authMutationRef.current = 'password';
    setCambiandoPassword(true);
    const sessionEpoch = sessionEpochRef.current;
    try {
      await api.cambiarPassword(payload);
      if (sessionEpoch !== sessionEpochRef.current) return;
      limpiarEstadoUsuario();
      setUsuario(null);
      setAvisoAuth('Contraseña actualizada. Iniciá sesión con tu nueva contraseña.');
    } catch (error) {
      if (sessionEpoch === sessionEpochRef.current) throw error;
    } finally {
      authMutationRef.current = null;
      setCambiandoPassword(false);
    }
  }

  async function handleCrearRutina(event: FormEvent) {
    event.preventDefault();
    if (!nuevaRutina.trim() || creandoRutina) return;
    const sessionEpoch = sessionEpochRef.current;
    setErrorGlobal(null);
    setAccionReintento(null);
    setCreandoRutina(true);
    try {
      const creada = await api.crearRutina(nuevaRutina.trim());
      if (sessionEpoch !== sessionEpochRef.current) return;
      setRutinas((prev) => [...prev, creada]);
      setNuevaRutina('');
      await cargarDetalle(creada.id);
    } catch (err) {
      if (sessionEpoch !== sessionEpochRef.current) return;
      setErrorGlobal(err instanceof Error ? err.message : 'Error al crear la rutina.');
      setAccionReintento(null);
    } finally {
      if (sessionEpoch === sessionEpochRef.current) {
        setCreandoRutina(false);
      }
    }
  }

  async function handleRenombrarRutina(event: FormEvent) {
    event.preventDefault();
    if (!rutinaActiva || !nombreEdicion.trim() || renombrandoRutina) return;
    const sessionEpoch = sessionEpochRef.current;
    const targetId = rutinaActiva.id;
    setErrorGlobal(null);
    setAccionReintento(null);
    setRenombrandoRutina(true);
    try {
      const actualizada = await api.renombrarRutina(targetId, nombreEdicion.trim());
      if (sessionEpoch !== sessionEpochRef.current) return;
      setRutinas((prev) => prev.map((r) => (r.id === actualizada.id ? actualizada : r)));
      setRutinaActiva((prev) =>
        prev && prev.id === targetId ? { ...prev, nombre: actualizada.nombre } : prev
      );
    } catch (err) {
      if (sessionEpoch !== sessionEpochRef.current) return;
      setErrorGlobal(err instanceof Error ? err.message : 'Error al renombrar la rutina.');
      setAccionReintento(null);
    } finally {
      if (sessionEpoch === sessionEpochRef.current) {
        setRenombrandoRutina(false);
      }
    }
  }

  async function handleEliminarRutina() {
    if (!rutinaActiva || eliminandoRutina) return;
    const sessionEpoch = sessionEpochRef.current;
    const targetId = rutinaActiva.id;
    setErrorGlobal(null);
    setAccionReintento(null);
    setEliminandoRutina(true);
    try {
      await api.eliminarRutina(targetId);
      if (sessionEpoch !== sessionEpochRef.current) return;
      setRutinas((prev) => prev.filter((r) => r.id !== targetId));
      setRutinaActiva((prev) => (prev?.id === targetId ? null : prev));
      if (rutinaSolicitadaRef.current !== targetId) return;

      setNombreEdicion('');
      const siguiente = rutinas.find((r) => r.id !== targetId);
      if (siguiente) {
        await cargarDetalle(siguiente.id);
      } else {
        rutinaSolicitadaRef.current = null;
        ++detalleRequestIdRef.current;
      }
    } catch (err) {
      if (sessionEpoch !== sessionEpochRef.current) return;
      setErrorGlobal(err instanceof Error ? err.message : 'Error al eliminar la rutina.');
      setAccionReintento(null);
    } finally {
      if (sessionEpoch === sessionEpochRef.current) {
        setEliminandoRutina(false);
      }
    }
  }

  async function handleCrearEjercicio(payload: CrearEjercicioPayload) {
    const sessionEpoch = sessionEpochRef.current;
    const creado = await api.crearEjercicio(payload);
    if (sessionEpoch !== sessionEpochRef.current) return;
    setEjercicios((prev) => [...prev, creado]);
    setEjercicioId(String(creado.id));
  }

  async function handleAgregarEjercicio(event: FormEvent) {
    event.preventDefault();
    if (!rutinaActiva || !ejercicioId || agregandoEjercicio) return;
    const sessionEpoch = sessionEpochRef.current;
    const targetId = rutinaActiva.id;
    setErrorGlobal(null);
    setAccionReintento(null);
    setAgregandoEjercicio(true);
    const siguientePosicion =
      rutinaActiva.ejercicios.reduce((max, item) => Math.max(max, item.posicion), 0) + 1;

    try {
      const item = await api.agregarEjercicioARutina(targetId, {
        ejercicioId: Number(ejercicioId),
        posicion: siguientePosicion,
        series: Number(series),
        repeticiones: Number(repeticiones),
        pesoKg: pesoKg.trim() === '' ? null : Number(pesoKg),
        descansoSegundos: descansoSegundos.trim() === '' ? null : Number(descansoSegundos),
        notas: notas.trim() === '' ? null : notas.trim(),
      });
      if (sessionEpoch !== sessionEpochRef.current) return;
      setRutinaActiva((prev) =>
        prev && prev.id === targetId ? { ...prev, ejercicios: [...prev.ejercicios, item] } : prev
      );
      setPesoKg('');
      setDescansoSegundos('');
      setNotas('');
    } catch (err) {
      if (sessionEpoch !== sessionEpochRef.current) return;
      setErrorGlobal(err instanceof Error ? err.message : 'Error al agregar el ejercicio.');
      setAccionReintento(null);
    } finally {
      if (sessionEpoch === sessionEpochRef.current) {
        setAgregandoEjercicio(false);
      }
    }
  }

  async function handleGuardarItem(itemId: number, payload: ActualizarEjercicioPayload) {
    if (!rutinaActiva) return;
    const sessionEpoch = sessionEpochRef.current;
    const targetId = rutinaActiva.id;
    const actualizado = await api.actualizarEjercicioEnRutina(targetId, itemId, payload);
    if (sessionEpoch !== sessionEpochRef.current) return;
    setRutinaActiva((prev) =>
      prev && prev.id === targetId
        ? {
            ...prev,
            ejercicios: prev.ejercicios.map((i) => (i.id === itemId ? actualizado : i)),
          }
        : prev
    );
  }

  async function handleQuitarItem(itemId: number) {
    if (!rutinaActiva) return;
    const sessionEpoch = sessionEpochRef.current;
    const targetId = rutinaActiva.id;
    setErrorGlobal(null);
    setAccionReintento(null);
    try {
      await api.quitarEjercicioDeRutina(targetId, itemId);
      if (sessionEpoch !== sessionEpochRef.current) return;
      setRutinaActiva((prev) =>
        prev && prev.id === targetId
          ? { ...prev, ejercicios: prev.ejercicios.filter((i) => i.id !== itemId) }
          : prev
      );
    } catch (err) {
      if (sessionEpoch !== sessionEpochRef.current) return;
      setErrorGlobal(err instanceof Error ? err.message : 'Error al quitar el ejercicio.');
      setAccionReintento(null);
    }
  }

  return (
    <div className="app-shell">
      <header className="app-header">
        <div className="app-header-brand">
          <h1>Rutinas de Gimnasio</h1>
          <p>Administrá tus ejercicios, series y repeticiones desde celular o escritorio.</p>
        </div>

        {usuario && (
          <div className="user-bar" aria-label="Cuenta activa">
            <div className="user-info">
              <span className="user-name">{usuario.nombre}</span>
              <span className="user-email">{usuario.email}</span>
              {usuario.rol === 'ADMIN' && <span className="role-badge">ADMIN</span>}
            </div>
            <div className="user-actions">
              <button
                type="button"
                className="btn-secondary"
                disabled={cambiandoPassword}
                onClick={() => setMostrarCambioPassword((prev) => !prev)}
              >
                Cambiar contraseña
              </button>
              <button
                type="button"
                className="btn-danger-ghost"
                disabled={cerrandoSesion || cambiandoPassword}
                onClick={() => void handleLogout()}
              >
                {cerrandoSesion ? 'Saliendo...' : 'Cerrar sesión'}
              </button>
            </div>
          </div>
        )}
      </header>

      {cerrandoSesion ? (
        <p className="loading-state">Cerrando sesión...</p>
      ) : falloCierre ? (
        <div className="banner-error" role="alert">
          <span>No se pudo cerrar la sesión. La cuenta puede seguir activa en este navegador.</span>
          <button type="button" className="btn-secondary" onClick={() => void handleLogout()}>
            Reintentar
          </button>
        </div>
      ) : verificandoSesion ? (
        <p className="loading-state">Verificando sesión...</p>
      ) : !usuario ? (
        <AuthScreen
          onAuthenticated={handleAuthenticated}
          aviso={avisoAuth}
          errorConexion={errorConexionAuth}
          onReintentarConexion={() => void verificarSesion()}
        />
      ) : (
        <>
          {mostrarCambioPassword && (
            <CambiarPasswordPanel
              onCambiarPassword={handleCambiarPassword}
              onCerrar={() => setMostrarCambioPassword(false)}
            />
          )}

          {errorGlobal && (
            <div className="banner-error" role="alert">
              <span>{errorGlobal}</span>
              {accionReintento ? (
                <button type="button" className="btn-secondary" onClick={accionReintento}>
                  Reintentar
                </button>
              ) : (
                <button
                  type="button"
                  className="btn-secondary"
                  onClick={() => setErrorGlobal(null)}
                >
                  Cerrar
                </button>
              )}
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
              <button type="submit" className="btn-primary" disabled={creandoRutina}>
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
                    <button type="submit" className="btn-secondary" disabled={renombrandoRutina}>
                      Renombrar
                    </button>
                  </form>
                  <button
                    type="button"
                    className="btn-danger-ghost"
                    disabled={eliminandoRutina}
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
                    <button type="submit" className="btn-primary" disabled={agregandoEjercicio}>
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
        </>
      )}
    </div>
  );
}
