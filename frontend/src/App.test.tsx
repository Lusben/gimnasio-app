import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { api } from './api';

vi.mock('./api', () => ({
  api: {
    listarEjercicios: vi.fn(),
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
});
