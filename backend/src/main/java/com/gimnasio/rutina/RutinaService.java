package com.gimnasio.rutina;

import com.gimnasio.common.CurrentUserProvider;
import com.gimnasio.common.ResourceNotFoundException;
import com.gimnasio.ejercicio.Ejercicio;
import com.gimnasio.ejercicio.EjercicioRepository;
import com.gimnasio.rutina.dto.ActualizarEjercicioRutinaRequest;
import com.gimnasio.rutina.dto.AgregarEjercicioRutinaRequest;
import com.gimnasio.rutina.dto.CrearRutinaRequest;
import com.gimnasio.rutina.dto.RutinaDetalleResponse;
import com.gimnasio.rutina.dto.RutinaEjercicioResponse;
import com.gimnasio.rutina.dto.RutinaResumenResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gimnasio.rutina.dto.ActualizarRutinaRequest;
@Service
public class RutinaService {

    private final RutinaRepository rutinaRepository;
    private final RutinaEjercicioRepository rutinaEjercicioRepository;
    private final EjercicioRepository ejercicioRepository;
    private final CurrentUserProvider currentUserProvider;

    public RutinaService(
            RutinaRepository rutinaRepository,
            RutinaEjercicioRepository rutinaEjercicioRepository,
            EjercicioRepository ejercicioRepository,
            CurrentUserProvider currentUserProvider) {
        this.rutinaRepository = rutinaRepository;
        this.rutinaEjercicioRepository = rutinaEjercicioRepository;
        this.ejercicioRepository = ejercicioRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional(readOnly = true)
    public List<RutinaResumenResponse> listar() {
        Long usuarioId = currentUserProvider.getCurrentUserId();
        return rutinaRepository.findByUsuarioIdOrderByIdAsc(usuarioId).stream()
                .map(RutinaResumenResponse::from)
                .toList();
    }

    @Transactional
    public RutinaResumenResponse crear(CrearRutinaRequest request) {
        Long usuarioId = currentUserProvider.getCurrentUserId();
        Rutina rutina = rutinaRepository.save(new Rutina(request.nombre().trim(), usuarioId));
        return RutinaResumenResponse.from(rutina);
    }

    @Transactional(readOnly = true)
    public RutinaDetalleResponse obtenerDetalle(Long rutinaId) {
        Rutina rutina = findOwnedRutina(rutinaId);
        List<RutinaEjercicioResponse> items = rutinaEjercicioRepository.findWithEjercicioByRutinaId(rutina.getId())
                .stream()
                .map(RutinaEjercicioResponse::from)
                .toList();
        return RutinaDetalleResponse.from(rutina, items);
    }

    @Transactional
    public RutinaEjercicioResponse agregarEjercicio(Long rutinaId, AgregarEjercicioRutinaRequest request) {
        Long usuarioId = currentUserProvider.getCurrentUserId();
        Rutina rutina = findOwnedRutina(rutinaId);
        Ejercicio ejercicio = ejercicioRepository.findVisibleByIdForUser(request.ejercicioId(), usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Ejercicio no encontrado: " + request.ejercicioId()));

        RutinaEjercicio item = new RutinaEjercicio(
                rutina,
                ejercicio,
                request.posicion(),
                request.series(),
                request.repeticiones(),
                request.pesoKg(),
                request.descansoSegundos(),
                request.notas()
        );
        return RutinaEjercicioResponse.from(rutinaEjercicioRepository.save(item));
    }

    @Transactional
    public RutinaEjercicioResponse actualizarEjercicio(
            Long rutinaId, Long itemId, ActualizarEjercicioRutinaRequest request) {
        findOwnedRutina(rutinaId);
        RutinaEjercicio item = rutinaEjercicioRepository.findWithEjercicioByIdAndRutinaId(itemId, rutinaId)
                .orElseThrow(() -> new ResourceNotFoundException("Item de rutina no encontrado: " + itemId));

        if (request.posicion() != null) {
            item.setPosicion(request.posicion());
        }
        if (request.series() != null) {
            item.setSeries(request.series());
        }
        if (request.repeticiones() != null) {
            item.setRepeticiones(request.repeticiones());
        }
        if (request.pesoKg() != null) {
            item.setPesoKg(request.pesoKg());
        }
        if (request.descansoSegundos() != null) {
            item.setDescansoSegundos(request.descansoSegundos());
        }
        if (request.notas() != null) {
            item.setNotas(request.notas());
        }
        return RutinaEjercicioResponse.from(rutinaEjercicioRepository.save(item));
    }

    @Transactional
    public void quitarEjercicio(Long rutinaId, Long itemId) {
        findOwnedRutina(rutinaId);
        RutinaEjercicio item = rutinaEjercicioRepository.findWithEjercicioByIdAndRutinaId(itemId, rutinaId)
                .orElseThrow(() -> new ResourceNotFoundException("Item de rutina no encontrado: " + itemId));
        rutinaEjercicioRepository.delete(item);
    }

    private Rutina findOwnedRutina(Long rutinaId) {
        Long usuarioId = currentUserProvider.getCurrentUserId();
        return rutinaRepository.findByIdAndUsuarioId(rutinaId, usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Rutina no encontrada: " + rutinaId));
    }

    @Transactional 
    public RutinaResumenResponse renombrar(Long rutinaId, ActualizarRutinaRequest
  request) {
        Rutina rutina = findOwnedRutina(rutinaId);
        rutina.setNombre(request.nombre().trim());
        Rutina rutinaGuardada = rutinaRepository.save(rutina);
        return RutinaResumenResponse.from(rutinaGuardada);
    }

    @Transactional
    public void eliminar(Long rutinaId) {
        Rutina rutina = findOwnedRutina(rutinaId);
        rutinaRepository.delete(rutina);

    }
}


