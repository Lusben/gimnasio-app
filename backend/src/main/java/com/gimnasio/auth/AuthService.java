package com.gimnasio.auth;

import com.gimnasio.auth.RefreshTokenService.IssuedRefreshToken;
import com.gimnasio.auth.RefreshTokenService.RotatedRefreshToken;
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
import com.gimnasio.usuario.UsuarioRepository.UsuarioAuthView;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String TOKEN_TYPE_BEARER = "Bearer";

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final CurrentUserProvider currentUserProvider;

    public AuthService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            CurrentUserProvider currentUserProvider) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional
    public AuthSessionResult register(RegisterRequest request) {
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
        return issueSession(saved);
    }

    @Transactional
    public AuthSessionResult login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        // Verify BCrypt against a lightweight projection before acquiring the user row lock.
        UsuarioAuthView candidate = usuarioRepository.findAuthViewByEmailIgnoreCase(normalizedEmail)
                .filter(existing -> passwordEncoder.matches(request.password(), existing.getPasswordHash()))
                .orElseThrow(() -> new InvalidCredentialsException("Credenciales inválidas"));

        Usuario locked = usuarioRepository.findByIdForUpdate(candidate.getId())
                .filter(current -> candidate.getPasswordHash().equals(current.getPasswordHash()))
                .orElseThrow(() -> new InvalidCredentialsException("Credenciales inválidas"));

        return issueSession(locked);
    }

    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public AuthSessionResult refresh(String rawRefreshToken) {
        RotatedRefreshToken rotated = refreshTokenService.rotate(rawRefreshToken);
        Usuario usuario = usuarioRepository.findById(rotated.usuarioId())
                .orElseThrow(() -> {
                    refreshTokenService.revokeAllForUser(rotated.usuarioId());
                    return new InvalidCredentialsException("Usuario no disponible");
                });

        String accessToken = jwtService.generateToken(usuario);
        AuthResponse response = new AuthResponse(
                accessToken,
                TOKEN_TYPE_BEARER,
                jwtService.getExpirationSeconds(),
                UsuarioResponse.from(usuario),
                rotated.familyId());
        return new AuthSessionResult(response, rotated.rawToken());
    }

    @Transactional
    public boolean logout(String rawRefreshToken, UUID sessionId) {
        boolean matched = refreshTokenService.revokeByRawToken(rawRefreshToken, sessionId);
        // Bodyless callers retain unconditional cookie clearing.
        return sessionId == null || matched;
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
        cambiarPassword(request, null);
    }

    @Transactional
    public boolean cambiarPassword(CambiarPasswordRequest request, String rawRefreshToken) {
        Long userId = currentUserProvider.getCurrentUserId();
        // Project a scalar so the persistence context cannot cache a stale Usuario before the lock.
        String currentHash = usuarioRepository.findPasswordHashById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado: " + userId));
        if (!passwordEncoder.matches(request.passwordActual(), currentHash)) {
            throw new InvalidCredentialsException("La contraseña actual es incorrecta");
        }
        String newHash = passwordEncoder.encode(request.passwordNueva());

        Usuario usuario = usuarioRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado: " + userId));
        if (!currentHash.equals(usuario.getPasswordHash())) {
            throw new InvalidCredentialsException("La contraseña actual es incorrecta");
        }
        usuario.setPasswordHash(newHash);
        usuarioRepository.save(usuario);
        refreshTokenService.revokeAllForUser(userId);
        // Preserve the browser cookie if another active user replaced it in a different tab.
        return !refreshTokenService.isActiveTokenOfAnotherUser(rawRefreshToken, userId);
    }

    private AuthSessionResult issueSession(Usuario usuario) {
        String accessToken = jwtService.generateToken(usuario);
        IssuedRefreshToken refreshToken = refreshTokenService.issueForUser(usuario.getId());
        AuthResponse response = new AuthResponse(
                accessToken,
                TOKEN_TYPE_BEARER,
                jwtService.getExpirationSeconds(),
                UsuarioResponse.from(usuario),
                refreshToken.familyId());
        return new AuthSessionResult(response, refreshToken.rawToken());
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public record AuthSessionResult(AuthResponse response, String refreshToken) {
    }
}
