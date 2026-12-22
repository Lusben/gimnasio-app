import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { api } from './api';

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
});
