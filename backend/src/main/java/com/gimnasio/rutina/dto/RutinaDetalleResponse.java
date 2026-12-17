package com.gimnasio.rutina.dto;

import com.gimnasio.rutina.Rutina;
import java.util.List;

public record RutinaDetalleResponse(
        Long id,
        String nombre,
        List<RutinaEjercicioResponse> ejercicios
) {
    public static RutinaDetalleResponse from(Rutina rutina, List<RutinaEjercicioResponse> ejercicios) {
        return new RutinaDetalleResponse(rutina.getId(), rutina.getNombre(), ejercicios);
    }
}
