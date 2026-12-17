package com.gimnasio.ejercicio;

import com.gimnasio.ejercicio.dto.CrearEjercicioRequest;
import com.gimnasio.ejercicio.dto.EjercicioResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ejercicios")
public class EjercicioController {

    private final EjercicioService ejercicioService;

    public EjercicioController(EjercicioService ejercicioService) {
        this.ejercicioService = ejercicioService;
    }

    @GetMapping
    public List<EjercicioResponse> listar() {
        return ejercicioService.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EjercicioResponse crear(@Valid @RequestBody CrearEjercicioRequest request) {
        return ejercicioService.crear(request);
    }
}
