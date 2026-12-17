package com.gimnasio.rutina.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record AgregarEjercicioRutinaRequest(
        @NotNull Long ejercicioId,
        @NotNull @Positive Integer posicion,
        @NotNull @Positive Integer series,
        @NotNull @Positive Integer repeticiones,
        @PositiveOrZero BigDecimal pesoKg,
        @PositiveOrZero Integer descansoSegundos,
        @Size(max = 500) String notas
) {
}
