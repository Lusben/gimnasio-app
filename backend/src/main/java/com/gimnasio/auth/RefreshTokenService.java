package com.gimnasio.auth;

import com.gimnasio.security.InvalidCredentialsException;
import com.gimnasio.security.RefreshTokenProperties;
import com.gimnasio.usuario.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenService {

    public static final String REFRESH_COOKIE_PATH = "/api/auth";
    private static final int TOKEN_BYTES = 32;
    private static final Set<String> ALLOWED_SAME_SITE = Set.of("Strict", "Lax", "None");

    private final RefreshTokenRepository refreshTokenRepository;
    private final UsuarioRepository usuarioRepository;
    private final RefreshTokenProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            UsuarioRepository usuarioRepository,
            RefreshTokenProperties properties) {
        if (properties.expirationDays() <= 0) {
            throw new IllegalArgumentException("Refresh token expirationDays must be greater than 0");
        }
        if (properties.cookieName() == null || properties.cookieName().isBlank()) {
            throw new IllegalArgumentException("Refresh token cookieName must not be blank");
        }
        if (properties.cookieSameSite() == null || !ALLOWED_SAME_SITE.contains(properties.cookieSameSite())) {
            throw new IllegalArgumentException("Refresh token cookieSameSite must be one of Strict, Lax, or None");
        }
        if ("None".equals(properties.cookieSameSite()) && !properties.cookieSecure()) {
            throw new IllegalArgumentException("Refresh token cookieSecure must be true when cookieSameSite is None");
        }
        this.refreshTokenRepository = refreshTokenRepository;
        this.usuarioRepository = usuarioRepository;
        this.properties = properties;
    }

    @Transactional
    public IssuedRefreshToken issueForUser(Long usuarioId) {
        String rawToken = generateRawToken();
        String tokenHash = hashToken(rawToken);
        OffsetDateTime expiresAt = OffsetDateTime.now(ZoneOffset.UTC).plusDays(properties.expirationDays());
        UUID familyId = UUID.randomUUID();
        refreshTokenRepository.save(new RefreshToken(usuarioId, tokenHash, familyId, expiresAt));
        return new IssuedRefreshToken(rawToken, getMaxAgeSeconds(), familyId);
    }

    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public RotatedRefreshToken rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidCredentialsException("Refresh token faltante");
        }

        String tokenHash = hashToken(rawToken);
        if (!lockTokenOwner(tokenHash)) {
            throw new InvalidCredentialsException("Refresh token inválido");
        }
        RefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new InvalidCredentialsException("Refresh token inválido"));

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        if (existing.getRevocadoEn() != null) {
            // Reuse of an already-revoked token indicates potential theft: revoke the entire session family.
            refreshTokenRepository.revokeActiveByFamiliaId(existing.getFamiliaId(), now);
            throw new InvalidCredentialsException("Refresh token revocado");
        }

        if (!existing.getExpiraEn().isAfter(now)) {
            existing.revoke(now, null);
            refreshTokenRepository.save(existing);
            throw new InvalidCredentialsException("Refresh token expirado");
        }

        String newRawToken = generateRawToken();
        String newTokenHash = hashToken(newRawToken);
        existing.revoke(now, newTokenHash);
        refreshTokenRepository.save(existing);

        OffsetDateTime newExpiresAt = now.plusDays(properties.expirationDays());
        refreshTokenRepository.save(new RefreshToken(
                existing.getUsuarioId(),
                newTokenHash,
                existing.getFamiliaId(),
                newExpiresAt));

        return new RotatedRefreshToken(existing.getUsuarioId(), newRawToken, getMaxAgeSeconds(), existing.getFamiliaId());
    }

    @Transactional
    public boolean revokeByRawToken(String rawToken, UUID expectedFamilyId) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        String tokenHash = hashToken(rawToken);
        if (!lockTokenOwner(tokenHash)) {
            return false;
        }
        // The cookie resolves the family; the request ID is only a condition on that family.
        return refreshTokenRepository.findByTokenHash(tokenHash)
                .filter(token -> expectedFamilyId == null || expectedFamilyId.equals(token.getFamiliaId()))
                .map(token -> {
                    refreshTokenRepository.revokeActiveByFamiliaId(token.getFamiliaId(), OffsetDateTime.now(ZoneOffset.UTC));
                    return true;
                })
                .orElse(false);
    }

    @Transactional
    public void revokeAllForUser(Long usuarioId) {
        if (usuarioRepository.findByIdForUpdate(usuarioId).isPresent()) {
            refreshTokenRepository.revokeActiveByUsuarioId(usuarioId, OffsetDateTime.now(ZoneOffset.UTC));
        }
    }

    @Transactional(readOnly = true)
    public boolean isActiveTokenOfAnotherUser(String rawToken, Long currentUserId) {
        if (rawToken == null || rawToken.isBlank() || currentUserId == null) {
            return false;
        }
        String tokenHash = hashToken(rawToken);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return refreshTokenRepository.findByTokenHash(tokenHash)
                .filter(token -> !currentUserId.equals(token.getUsuarioId()))
                .filter(token -> token.getRevocadoEn() == null)
                .filter(token -> token.getExpiraEn().isAfter(now))
                .isPresent();
    }

    private boolean lockTokenOwner(String tokenHash) {
        // Resolve only the immutable owner; read token state fresh after acquiring the user lock.
        return refreshTokenRepository.findUsuarioIdByTokenHash(tokenHash)
                .flatMap(usuarioRepository::findByIdForUpdate)
                .isPresent();
    }

    public ResponseCookie buildRefreshCookie(String rawToken) {
        return ResponseCookie.from(properties.cookieName(), rawToken)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite(properties.cookieSameSite())
                .path(REFRESH_COOKIE_PATH)
                .maxAge(getMaxAgeSeconds())
                .build();
    }

    public ResponseCookie buildClearRefreshCookie() {
        return ResponseCookie.from(properties.cookieName(), "")
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite(properties.cookieSameSite())
                .path(REFRESH_COOKIE_PATH)
                .maxAge(0)
                .build();
    }

    public String getCookieName() {
        return properties.cookieName();
    }

    public long getMaxAgeSeconds() {
        return properties.expirationDays() * 24L * 60L * 60L;
    }

    String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        }
    }

    public record IssuedRefreshToken(String rawToken, long maxAgeSeconds, UUID familyId) {
    }

    public record RotatedRefreshToken(Long usuarioId, String rawToken, long maxAgeSeconds, UUID familyId) {
    }
}
