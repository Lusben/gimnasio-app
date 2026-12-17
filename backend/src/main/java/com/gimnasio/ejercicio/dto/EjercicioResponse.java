package com.gimnasio.ejercicio.dto;

import com.gimnasio.ejercicio.Ejercicio;
import com.gimnasio.ejercicio.MedioTipo;

public record EjercicioResponse(
        Long id,
        String nombre,
        String medioUrl,
        MedioTipo medioTipo,
        boolean catalogo
) {
    public static EjercicioResponse from(Ejercicio ejercicio) {
        return new EjercicioResponse(
                ejercicio.getId(),
                ejercicio.getNombre(),
                ejercicio.getMedioUrl(),
                ejercicio.getMedioTipo(),
                ejercicio.getUsuarioId() == null
        );
    }
}
