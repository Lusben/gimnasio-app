package com.gimnasio.auth;

import com.gimnasio.auth.dto.AuthResponse;
import com.gimnasio.auth.dto.CambiarPasswordRequest;
import com.gimnasio.auth.dto.LoginRequest;
import com.gimnasio.auth.dto.RegisterRequest;
import com.gimnasio.auth.dto.UsuarioResponse;
import com.gimnasio.common.ConflictException;
import com.gimnasio.common.CurrentUserProvider;
import com.gimnasio.common.ResourceNotFoundException;
import com.gimnasio.security.InvalidCredentialsException;
import com.gimnasio.security.JwtService;
import com.gimnasio.usuario.Rol;
import com.gimnasio.usuario.Usuario;
import com.gimnasio.usuario.UsuarioRepository;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String TOKEN_TYPE_BEARER = "Bearer";

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentUserProvider currentUserProvider;

    public AuthService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            CurrentUserProvider currentUserProvider) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        if (usuarioRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("Ya existe una cuenta con ese email");
        }

        Usuario usuario = new Usuario(
                normalizedEmail,
                request.nombre().trim(),
                passwordEncoder.encode(request.password()),
                Rol.USER
        );
        Usuario saved = usuarioRepository.save(usuario);
        String token = jwtService.generateToken(saved);
        return new AuthResponse(token, TOKEN_TYPE_BEARER, jwtService.getExpirationSeconds(), UsuarioResponse.from(saved));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(existing -> passwordEncoder.matches(request.password(), existing.getPasswordHash()))
                .orElseThrow(() -> new InvalidCredentialsException("Credenciales inválidas"));

        String token = jwtService.generateToken(usuario);
        return new AuthResponse(token, TOKEN_TYPE_BEARER, jwtService.getExpirationSeconds(), UsuarioResponse.from(usuario));
    }

    @Transactional(readOnly = true)
    public UsuarioResponse me() {
        Long userId = currentUserProvider.getCurrentUserId();
        Usuario usuario = usuarioRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado: " + userId));
        return UsuarioResponse.from(usuario);
    }


    @Transactional
    public void cambiarPassword(CambiarPasswordRequest request) {
        Long userId = currentUserProvider.getCurrentUserId();
        Usuario usuario = usuarioRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado: " + userId));

        if (!passwordEncoder.matches(request.passwordActual(), usuario.getPasswordHash())) {
            throw new InvalidCredentialsException("La contraseña actual es incorrecta");
        }

        usuario.setPasswordHash(passwordEncoder.encode(request.passwordNueva()));
        usuarioRepository.save(usuario);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
