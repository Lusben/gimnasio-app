package com.gimnasio.admin;

import com.gimnasio.ejercicio.EjercicioRepository;
import com.gimnasio.rutina.RutinaRepository;
import com.gimnasio.usuario.UsuarioRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UsuarioRepository usuarioRepository;
    private final RutinaRepository rutinaRepository;
    private final EjercicioRepository ejercicioRepository;

    public AdminController(
            UsuarioRepository usuarioRepository,
            RutinaRepository rutinaRepository,
            EjercicioRepository ejercicioRepository) {
        this.usuarioRepository = usuarioRepository;
        this.rutinaRepository = rutinaRepository;
        this.ejercicioRepository = ejercicioRepository;
    }

    @GetMapping("/resumen")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminResumenResponse resumen() {
        return new AdminResumenResponse(
                usuarioRepository.count(),
                rutinaRepository.count(),
                ejercicioRepository.count());
    }
}
