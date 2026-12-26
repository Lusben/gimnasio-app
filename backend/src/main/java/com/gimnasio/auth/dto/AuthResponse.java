package com.gimnasio.auth.dto;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        UsuarioResponse usuario
) {
}
