package com.gimnasio.rutina.dto;

import com.gimnasio.rutina.Rutina;

public record RutinaResumenResponse(
        Long id,
        String nombre
) {
    public static RutinaResumenResponse from(Rutina rutina) {
        return new RutinaResumenResponse(rutina.getId(), rutina.getNombre());
    }
}
