package com.gimnasio.security;

import com.gimnasio.usuario.Rol;
import com.gimnasio.usuario.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;
    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_ROL = "rol";

    private final SecretKey signingKey;
    private final long expirationMinutes;

    public JwtService(JwtProperties properties) {
        String secret = properties.secret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "JWT secret must be at least " + MIN_SECRET_BYTES + " UTF-8 bytes long");
        }
        if (properties.expirationMinutes() <= 0) {
            throw new IllegalArgumentException("JWT expirationMinutes must be greater than 0");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMinutes = properties.expirationMinutes();
    }

    public String generateToken(Usuario usuario) {
        Instant now = Instant.now();
        Instant expiration = now.plusSeconds(getExpirationSeconds());

        return Jwts.builder()
                .subject(String.valueOf(usuario.getId()))
                .claim(CLAIM_EMAIL, usuario.getEmail())
                .claim(CLAIM_ROL, usuario.getRol().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public AuthenticatedUser parseToken(String token) {
        Jws<Claims> jws = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token);

        if (!Jwts.SIG.HS256.getId().equals(jws.getHeader().getAlgorithm())) {
            throw new IllegalArgumentException("Unexpected JWT algorithm");
        }

        Claims claims = jws.getPayload();
        if (claims.getExpiration() == null) {
            throw new IllegalArgumentException("JWT token is missing expiration claim");
        }

        String subject = claims.getSubject();
        String email = claims.get(CLAIM_EMAIL, String.class);
        String rolValue = claims.get(CLAIM_ROL, String.class);

        if (subject == null || subject.isBlank()
                || email == null || email.isBlank()
                || rolValue == null || rolValue.isBlank()) {
            throw new IllegalArgumentException("JWT token is missing required claims");
        }

        Long userId = Long.valueOf(subject);
        Rol rol = Rol.valueOf(rolValue);
        return new AuthenticatedUser(userId, email, rol);
    }

    public long getExpirationSeconds() {
        return expirationMinutes * 60;
    }
}
