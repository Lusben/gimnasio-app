package com.gimnasio.ejercicio;

import com.gimnasio.common.CurrentUserProvider;
import com.gimnasio.ejercicio.dto.CrearEjercicioRequest;
import com.gimnasio.ejercicio.dto.EjercicioResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EjercicioService {

    private final EjercicioRepository ejercicioRepository;
    private final CurrentUserProvider currentUserProvider;

    public EjercicioService(EjercicioRepository ejercicioRepository, CurrentUserProvider currentUserProvider) {
        this.ejercicioRepository = ejercicioRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional(readOnly = true)
    public List<EjercicioResponse> listar() {
        Long usuarioId = currentUserProvider.getCurrentUserId();
        return ejercicioRepository.findVisibleForUser(usuarioId).stream()
                .map(EjercicioResponse::from)
                .toList();
    }

    @Transactional
    public EjercicioResponse crear(CrearEjercicioRequest request) {
        Long usuarioId = currentUserProvider.getCurrentUserId();
        Ejercicio ejercicio = new Ejercicio(
                request.nombre().trim(),
                request.medioUrl(),
                request.medioTipo(),
                usuarioId
        );
        return EjercicioResponse.from(ejercicioRepository.save(ejercicio));
    }
}
