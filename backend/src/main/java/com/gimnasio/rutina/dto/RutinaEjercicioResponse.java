package com.gimnasio.rutina.dto;

import com.gimnasio.ejercicio.MedioTipo;
import com.gimnasio.rutina.RutinaEjercicio;
import java.math.BigDecimal;

public record RutinaEjercicioResponse(
        Long id,
        Long ejercicioId,
        String ejercicioNombre,
        String medioUrl,
        MedioTipo medioTipo,
        Integer posicion,
        Integer series,
        Integer repeticiones,
        BigDecimal pesoKg,
        Integer descansoSegundos,
        String notas
) {
    public static RutinaEjercicioResponse from(RutinaEjercicio item) {
        return new RutinaEjercicioResponse(
                item.getId(),
                item.getEjercicio().getId(),
                item.getEjercicio().getNombre(),
                item.getEjercicio().getMedioUrl(),
                item.getEjercicio().getMedioTipo(),
                item.getPosicion(),
                item.getSeries(),
                item.getRepeticiones(),
                item.getPesoKg(),
                item.getDescansoSegundos(),
                item.getNotas()
        );
    }
}
