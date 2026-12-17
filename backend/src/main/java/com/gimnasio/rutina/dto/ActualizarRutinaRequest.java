package com.gimnasio.rutina.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ActualizarRutinaRequest(
    @NotBlank @Size(max = 120) String nombre
) {
}
