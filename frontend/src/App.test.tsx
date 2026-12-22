import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { api } from './api';
import { EjercicioMedia } from './components/EjercicioMedia';
import type { RutinaDetalle, RutinaEjercicio } from './types';

vi.mock('./api', () => ({
  api: {
    listarEjercicios: vi.fn(),
    crearEjercicio: vi.fn(),
    listarRutinas: vi.fn(),
    crearRutina: vi.fn(),
    obtenerRutina: vi.fn(),
    renombrarRutina: vi.fn(),
    eliminarRutina: vi.fn(),
    agregarEjercicioARutina: vi.fn(),
    actualizarEjercicioEnRutina: vi.fn(),
    quitarEjercicioDeRutina: vi.fn(),
  },
}));

const mockedApi = vi.mocked(api);

describe('App — pantalla de rutina responsive', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedApi.listarEjercicios.mockResolvedValue([
      { id: 1, nombre: 'Press de banca', medioUrl: null, medioTipo: null, catalogo: true },
    ]);
    mockedApi.listarRutinas.mockResolvedValue([{ id: 10, nombre: 'Empuje A' }]);
    mockedApi.obtenerRutina.mockResolvedValue({
      id: 10,
      nombre: 'Empuje A',
      ejercicios: [
        {
          id: 100,
          ejercicioId: 1,
          ejercicioNombre: 'Press de banca',
          medioUrl: null,
          medioTipo: null,
          posicion: 1,
          series: 3,
          repeticiones: 10,
          pesoKg: null,
          descansoSegundos: 90,
          notas: null,
        },
      ],
    });
  });

  it('muestra la rutina activa con marcador visual cuando falta el medio', async () => {
    render(<App />);

    expect(await screen.findByText('1. Press de banca')).toBeInTheDocument();
    expect(screen.getByLabelText('Sin demostración visual para Press de banca')).toBeInTheDocument();
  });

  it('conserva los cambios ante error de red y permite reintentar hasta guardar', async () => {
    const user = userEvent.setup();
    mockedApi.actualizarEjercicioEnRutina
      .mockRejectedValueOnce(new Error('Sin conexión'))
      .mockResolvedValueOnce({
        id: 100,
        ejercicioId: 1,
        ejercicioNombre: 'Press de banca',
        medioUrl: null,
        medioTipo: null,
        posicion: 1,
        series: 4,
        repeticiones: 8,
        pesoKg: null,
        descansoSegundos: 90,
        notas: null,
      });

    render(<App />);
    await screen.findByText('1. Press de banca');

    const card = screen.getByRole('article', { name: 'Press de banca' });
    const seriesInput = card.querySelector('input[type="number"]') as HTMLInputElement;
    const repsInput = card.querySelectorAll('input[type="number"]')[1] as HTMLInputElement;

    await user.clear(seriesInput);
    await user.type(seriesInput, '4');
    await user.clear(repsInput);
    await user.type(repsInput, '8');

    await user.click(screen.getByRole('button', { name: 'Guardar cambios' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/Sin conexión/);
    expect(seriesInput).toHaveValue(4);
    expect(repsInput).toHaveValue(8);

    await user.click(screen.getByRole('button', { name: 'Reintentar' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('Cambios guardados.');
    });
    expect(mockedApi.actualizarEjercicioEnRutina).toHaveBeenCalledTimes(2);
  });

  it('conserva ediciones posteriores al envío y solo confirma el borrador guardado', async () => {
    let completar!: (item: RutinaEjercicio) => void;
    mockedApi.actualizarEjercicioEnRutina.mockReturnValueOnce(new Promise((resolve) => {
      completar = resolve;
    }));
    render(<App />);
    const card = await screen.findByRole('article', { name: 'Press de banca' });
    const series = within(card).getByLabelText('Series');
    const guardar = within(card).getByRole('button', { name: 'Guardar cambios' });
    fireEvent.change(series, { target: { value: '4' } });
    fireEvent.click(guardar);
    expect(guardar).toBeDisabled();
    fireEvent.change(series, { target: { value: '5' } });

    const detalle = await mockedApi.obtenerRutina.mock.results[0].value as RutinaDetalle;
    completar({ ...detalle.ejercicios[0], series: 4 });
    await waitFor(() => expect(guardar).toBeEnabled());
    expect(series).toHaveValue(5);
    expect(within(card).queryByRole('status')).not.toBeInTheDocument();

    mockedApi.actualizarEjercicioEnRutina.mockResolvedValueOnce({ ...detalle.ejercicios[0], series: 5 });
    fireEvent.click(guardar);
    expect(await within(card).findByRole('status')).toHaveTextContent('Cambios guardados.');
    fireEvent.change(series, { target: { value: '6' } });
    expect(within(card).queryByRole('status')).not.toBeInTheDocument();
  });

  it.each(['crear', 'seleccionar'])('mantiene la rutina activa al %s durante un borrado', async (accion) => {
    const a = { id: 10, nombre: 'Empuje A' };
    const b = { id: 20, nombre: 'Piernas' };
    const c = { id: 30, nombre: 'Tirón' };
    mockedApi.listarRutinas.mockResolvedValueOnce(accion === 'crear' ? [a] : [a, c, b]);
    mockedApi.obtenerRutina.mockImplementation(async (id) => ({
      ...[a, b, c].find((r) => r.id === id)!, ejercicios: [],
    }));
    let completar!: () => void;
    mockedApi.eliminarRutina.mockReturnValueOnce(new Promise((resolve) => {
      completar = resolve;
    }));
    render(<App />);
    fireEvent.click(await screen.findByRole('button', { name: 'Eliminar rutina' }));
    if (accion === 'crear') {
      mockedApi.crearRutina.mockResolvedValueOnce(b);
      fireEvent.change(screen.getByLabelText('Nombre de nueva rutina'), { target: { value: b.nombre } });
      fireEvent.click(screen.getByRole('button', { name: 'Crear' }));
    } else {
      fireEvent.click(screen.getByRole('button', { name: b.nombre }));
    }
    await screen.findByDisplayValue(b.nombre);
    completar();
    await waitFor(() => expect(screen.queryByRole('button', { name: a.nombre })).not.toBeInTheDocument());
    expect(screen.getByRole('button', { name: b.nombre })).toHaveClass('active');
    expect(screen.getByLabelText('Nombre de rutina activa')).toHaveValue(b.nombre);
  });

  it('permite crear un ejercicio personalizado y lo selecciona en el catálogo', async () => {
    const user = userEvent.setup();
    mockedApi.crearEjercicio.mockResolvedValueOnce({
      id: 2,
      nombre: 'Sentadilla búlgara',
      medioUrl: 'https://ejemplo.com/bulgara.gif',
      medioTipo: 'GIF',
      catalogo: false,
    });

    render(<App />);
    await screen.findByText('1. Press de banca');

    await user.type(screen.getByLabelText('Nombre'), 'Sentadilla búlgara');
    await user.type(screen.getByLabelText('URL del medio'), 'https://ejemplo.com/bulgara.gif');
    await user.selectOptions(screen.getByLabelText('Tipo de medio'), 'GIF');
    await user.click(screen.getByRole('button', { name: 'Crear ejercicio' }));

    await waitFor(() => {
      expect(mockedApi.crearEjercicio).toHaveBeenCalledWith({
        nombre: 'Sentadilla búlgara',
        medioUrl: 'https://ejemplo.com/bulgara.gif',
        medioTipo: 'GIF',
      });
    });

    const selectEjercicio = screen.getByLabelText('Ejercicio') as HTMLSelectElement;
    expect(selectEjercicio).toHaveValue('2');
    expect(screen.getByRole('option', { name: 'Sentadilla búlgara' })).toBeInTheDocument();
    expect(screen.getByLabelText('Nombre')).toHaveValue('');
  });

  it('conserva los datos del ejercicio personalizado si falla la red y permite reintentar', async () => {
    const user = userEvent.setup();
    mockedApi.crearEjercicio
      .mockRejectedValueOnce(new Error('Sin conexión'))
      .mockResolvedValueOnce({
        id: 3,
        nombre: 'Face pull',
        medioUrl: null,
        medioTipo: null,
        catalogo: false,
      });

    render(<App />);
    await screen.findByText('1. Press de banca');

    await user.type(screen.getByLabelText('Nombre'), 'Face pull');
    await user.click(screen.getByRole('button', { name: 'Crear ejercicio' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/Sin conexión/);
    expect(screen.getByLabelText('Nombre')).toHaveValue('Face pull');

    await user.click(screen.getByRole('button', { name: 'Reintentar' }));

    await waitFor(() => {
      expect(screen.getByLabelText('Ejercicio')).toHaveValue('3');
    });
    expect(mockedApi.crearEjercicio).toHaveBeenCalledTimes(2);
    expect(mockedApi.crearEjercicio).toHaveBeenNthCalledWith(1, {
      nombre: 'Face pull',
      medioUrl: null,
      medioTipo: null,
    });
    expect(mockedApi.crearEjercicio).toHaveBeenNthCalledWith(2, {
      nombre: 'Face pull',
      medioUrl: null,
      medioTipo: null,
    });
  });

  it('maneja errores al cambiar de rutina y reintenta solo esa carga sin reiniciar la pantalla', async () => {
    const user = userEvent.setup();
    mockedApi.listarRutinas.mockResolvedValue([
      { id: 10, nombre: 'Empuje A' },
      { id: 20, nombre: 'Tirón B' },
    ]);
    mockedApi.obtenerRutina.mockImplementation((id) => {
      if (id === 10) {
        return Promise.resolve({
          id: 10,
          nombre: 'Empuje A',
          ejercicios: [],
        });
      }
      return Promise.reject(new Error('Fallo al cargar Tirón B'));
    });

    render(<App />);
    await screen.findByDisplayValue('Empuje A');

    await user.click(screen.getByRole('button', { name: 'Tirón B' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Fallo al cargar Tirón B');

    mockedApi.obtenerRutina.mockResolvedValueOnce({
      id: 20,
      nombre: 'Tirón B',
      ejercicios: [],
    });

    await user.click(screen.getByRole('button', { name: 'Reintentar' }));

    expect(await screen.findByDisplayValue('Tirón B')).toBeInTheDocument();
    expect(mockedApi.listarRutinas).toHaveBeenCalledTimes(1);
    expect(mockedApi.obtenerRutina).toHaveBeenLastCalledWith(20);
  });

  it('ignora respuestas obsoletas al cambiar rápido entre rutinas', async () => {
    const user = userEvent.setup();
    let resolveTiron!: (value: RutinaDetalle) => void;
    const tironPromise = new Promise<RutinaDetalle>((resolve) => {
      resolveTiron = resolve;
    });

    mockedApi.listarRutinas.mockResolvedValue([
      { id: 10, nombre: 'Empuje A' },
      { id: 20, nombre: 'Tirón B' },
    ]);
    mockedApi.obtenerRutina.mockImplementation((id) => {
      if (id === 20) return tironPromise;
      return Promise.resolve({
        id: 10,
        nombre: 'Empuje A',
        ejercicios: [],
      });
    });

    render(<App />);
    await screen.findByDisplayValue('Empuje A');

    await user.click(screen.getByRole('button', { name: 'Tirón B' }));
    await user.click(screen.getByRole('button', { name: 'Empuje A' }));

    resolveTiron({ id: 20, nombre: 'Tirón B', ejercicios: [] });

    await waitFor(() => {
      expect(screen.getByLabelText('Nombre de rutina activa')).toHaveValue('Empuje A');
    });
  });

  it('deshabilita Agregar a la rutina mientras la petición está en curso', async () => {
    const user = userEvent.setup();
    let resolveAgregar!: (value: RutinaEjercicio) => void;
    mockedApi.agregarEjercicioARutina.mockReturnValueOnce(
      new Promise<RutinaEjercicio>((resolve) => {
        resolveAgregar = resolve;
      })
    );

    render(<App />);
    await screen.findByText('1. Press de banca');

    const submitButton = screen.getByRole('button', { name: 'Agregar a la rutina' });
    await user.click(submitButton);
    expect(submitButton).toBeDisabled();

    await user.click(submitButton);
    expect(mockedApi.agregarEjercicioARutina).toHaveBeenCalledTimes(1);

    resolveAgregar({
      id: 101,
      ejercicioId: 1,
      ejercicioNombre: 'Press de banca',
      medioUrl: null,
      medioTipo: null,
      posicion: 2,
      series: 3,
      repeticiones: 10,
      pesoKg: null,
      descansoSegundos: null,
      notas: null,
    });

    await waitFor(() => {
      expect(submitButton).toBeEnabled();
    });
    expect(await screen.findByText('2. Press de banca')).toBeInTheDocument();
  });

  it('muestra error en nombre de solo espacios y deshabilita Tipo de medio sin URL', async () => {
    const user = userEvent.setup();

    render(<App />);
    await screen.findByText('1. Press de banca');

    expect(screen.getByLabelText('Tipo de medio')).toBeDisabled();

    await user.type(screen.getByLabelText('Nombre'), '   ');
    await user.click(screen.getByRole('button', { name: 'Crear ejercicio' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Ingresá un nombre válido para el ejercicio.'
    );
    expect(mockedApi.crearEjercicio).not.toHaveBeenCalled();
  });

  it('reinicia el estado de error de EjercicioMedia al cambiar la URL', () => {
    const { rerender } = render(
      <EjercicioMedia
        nombre="Press"
        medioUrl="https://ejemplo.com/roto.png"
        medioTipo="IMAGEN"
      />
    );

    fireEvent.error(screen.getByRole('img', { name: 'Demostración de Press' }));
    expect(screen.getByLabelText('Sin demostración visual para Press')).toBeInTheDocument();

    rerender(
      <EjercicioMedia
        nombre="Press"
        medioUrl="https://ejemplo.com/valido.png"
        medioTipo="IMAGEN"
      />
    );
    expect(screen.getByRole('img', { name: 'Demostración de Press' })).toHaveAttribute(
      'src',
      'https://ejemplo.com/valido.png'
    );
  });

  it('respeta prefers-reduced-motion en el render inicial de GIFs sin montar la imagen', () => {
    const originalMatchMedia = window.matchMedia;
    window.matchMedia = vi.fn().mockImplementation((query: string) => ({
      matches: query === '(prefers-reduced-motion: reduce)',
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    }));

    try {
      render(
        <EjercicioMedia
          nombre="Remo"
          medioUrl="https://ejemplo.com/remo.gif"
          medioTipo="GIF"
        />
      );
      expect(screen.getByText('Movimiento reducido')).toBeInTheDocument();
      expect(screen.queryByRole('img', { name: 'Demostración de Remo' })).not.toBeInTheDocument();
    } finally {
      window.matchMedia = originalMatchMedia;
    }
  });
});
