package com.gimnasio.ejercicio.dto;

import com.gimnasio.ejercicio.MedioTipo;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CrearEjercicioRequest(
        @NotBlank @Size(max = 120) String nombre,
        @Size(max = 500) String medioUrl,
        MedioTipo medioTipo
) {
}
