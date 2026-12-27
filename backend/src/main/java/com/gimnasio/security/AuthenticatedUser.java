package com.gimnasio.security;

import com.gimnasio.usuario.Rol;

public record AuthenticatedUser(Long id, String email, Rol rol) {
}
