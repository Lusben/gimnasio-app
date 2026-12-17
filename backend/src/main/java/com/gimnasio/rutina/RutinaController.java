package com.gimnasio.rutina;

import com.gimnasio.rutina.dto.ActualizarEjercicioRutinaRequest;
import com.gimnasio.rutina.dto.AgregarEjercicioRutinaRequest;
import com.gimnasio.rutina.dto.CrearRutinaRequest;
import com.gimnasio.rutina.dto.RutinaDetalleResponse;
import com.gimnasio.rutina.dto.RutinaEjercicioResponse;
import com.gimnasio.rutina.dto.RutinaResumenResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.gimnasio.rutina.dto.ActualizarRutinaRequest;

@RestController
@RequestMapping("/api/rutinas")
public class RutinaController {

    private final RutinaService rutinaService;

    public RutinaController(RutinaService rutinaService) {
        this.rutinaService = rutinaService;
    }

    @GetMapping
    public List<RutinaResumenResponse> listar() {
        return rutinaService.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RutinaResumenResponse crear(@Valid @RequestBody CrearRutinaRequest request) {
        return rutinaService.crear(request);
    }

    @GetMapping("/{id}")
    public RutinaDetalleResponse obtenerDetalle(@PathVariable Long id) {
        return rutinaService.obtenerDetalle(id);
    }

    @PostMapping("/{id}/ejercicios")
    @ResponseStatus(HttpStatus.CREATED)
    public RutinaEjercicioResponse agregarEjercicio(
            @PathVariable Long id, @Valid @RequestBody AgregarEjercicioRutinaRequest request) {
        return rutinaService.agregarEjercicio(id, request);
    }

    @PatchMapping("/{id}/ejercicios/{itemId}")
    public RutinaEjercicioResponse actualizarEjercicio(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @Valid @RequestBody ActualizarEjercicioRutinaRequest request) {
        return rutinaService.actualizarEjercicio(id, itemId, request);
    }

    @DeleteMapping("/{id}/ejercicios/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitarEjercicio(@PathVariable Long id, @PathVariable Long itemId) {
        rutinaService.quitarEjercicio(id, itemId);
    }

    @PatchMapping("/{id}")
    public RutinaResumenResponse actualizar(@PathVariable Long id, @Valid @RequestBody ActualizarRutinaRequest request) {
        return rutinaService.renombrar(id, request);

    }
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long id) {
        rutinaService.eliminar(id);
    }

}
