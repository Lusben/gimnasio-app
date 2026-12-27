package com.gimnasio.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gimnasio.usuario.Rol;
import com.gimnasio.usuario.Usuario;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class JwtServiceTest {

    private static final String TEST_SECRET = "test-secret-key-with-more-than-32-bytes-length";
    private static final String OTHER_SECRET = "another-secret-key-with-more-than-32-bytes-length";

    @Test
    void generaYValidaTokenConClaimsDeUsuario() {
        JwtService jwtService = new JwtService(new JwtProperties(TEST_SECRET, 30));
        Usuario usuario = new Usuario("user@gimnasio.local", "User", "hash", Rol.USER);
        ReflectionTestUtils.setField(usuario, "id", 42L);

        String token = jwtService.generateToken(usuario);
        AuthenticatedUser parsed = jwtService.parseToken(token);

        assertThat(parsed.id()).isEqualTo(42L);
        assertThat(parsed.email()).isEqualTo("user@gimnasio.local");
        assertThat(parsed.rol()).isEqualTo(Rol.USER);
        assertThat(jwtService.getExpirationSeconds()).isEqualTo(1800L);
    }

    @Test
    void rechazaTokenConFirmaInvalida() {
        JwtService issuer = new JwtService(new JwtProperties(TEST_SECRET, 30));
        JwtService verifier = new JwtService(new JwtProperties(OTHER_SECRET, 30));
        Usuario usuario = new Usuario("user@gimnasio.local", "User", "hash", Rol.USER);
        ReflectionTestUtils.setField(usuario, "id", 7L);

        String token = issuer.generateToken(usuario);

        assertThatThrownBy(() -> verifier.parseToken(token))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void rechazaTokenExpirado() {
        JwtService jwtService = new JwtService(new JwtProperties(TEST_SECRET, 30));
        Instant past = Instant.now().minusSeconds(120);
        String expiredToken = Jwts.builder()
                .subject("7")
                .claim("email", "user@gimnasio.local")
                .claim("rol", "USER")
                .issuedAt(Date.from(past.minusSeconds(60)))
                .expiration(Date.from(past))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> jwtService.parseToken(expiredToken))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void rechazaSecretoMenorATreintaYDosBytes() {
        assertThatThrownBy(() -> new JwtService(new JwtProperties("demasiado-corto", 30)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rechazaTokenConAlgoritmoDistintoDeHs256() {
        String longSecret = "test-secret-key-long-enough-for-hs384-algorithm-48b";
        JwtService jwtService = new JwtService(new JwtProperties(longSecret, 30));
        Instant now = Instant.now();
        String hs384Token = Jwts.builder()
                .subject("7")
                .claim("email", "user@gimnasio.local")
                .claim("rol", "USER")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(longSecret.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS384)
                .compact();

        assertThatThrownBy(() -> jwtService.parseToken(hs384Token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("algorithm");
    }

    @Test
    void rechazaTokenSinExpiracion() {
        JwtService jwtService = new JwtService(new JwtProperties(TEST_SECRET, 30));
        String tokenSinExp = Jwts.builder()
                .subject("7")
                .claim("email", "user@gimnasio.local")
                .claim("rol", "USER")
                .issuedAt(Date.from(Instant.now()))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> jwtService.parseToken(tokenSinExp))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expiration");
    }

    @Test
    void sentinelBcryptDeMigracionNoCoincideConPasswords() {
        String sentinel = "$2a$10$......................u..............................";
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        assertThat(sentinel).hasSize(60);
        assertThat(encoder.matches("demo1234", sentinel)).isFalse();
        assertThat(encoder.matches("", sentinel)).isFalse();
        assertThat(encoder.matches("password", sentinel)).isFalse();
    }
}
