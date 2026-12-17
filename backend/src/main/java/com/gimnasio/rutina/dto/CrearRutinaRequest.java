package com.gimnasio.rutina.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CrearRutinaRequest(
        @NotBlank @Size(max = 120) String nombre
) {
}
