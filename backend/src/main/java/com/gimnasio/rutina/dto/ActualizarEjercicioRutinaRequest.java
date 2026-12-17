package com.gimnasio.rutina.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ActualizarEjercicioRutinaRequest(
        @Positive Integer posicion,
        @Positive Integer series,
        @Positive Integer repeticiones,
        @PositiveOrZero BigDecimal pesoKg,
        @PositiveOrZero Integer descansoSegundos,
        @Size(max = 500) String notas
) {
}
