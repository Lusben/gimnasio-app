package com.gimnasio.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gimnasio.security.RefreshTokenProperties;
import com.gimnasio.usuario.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.ResponseCookie;

class RefreshTokenServiceTest {

    @Test
    void generaTokensUnicosYHashSha256HexDeterministico() {
        RefreshTokenService service = new RefreshTokenService(
                Mockito.mock(RefreshTokenRepository.class),
                Mockito.mock(UsuarioRepository.class),
                new RefreshTokenProperties(14, "refresh_token", false, "Lax"));

        String token1 = service.generateRawToken();
        String token2 = service.generateRawToken();
        String hash1a = service.hashToken(token1);
        String hash1b = service.hashToken(token1);

        assertThat(token1).isNotBlank().isNotEqualTo(token2);
        assertThat(hash1a).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(hash1a).isEqualTo(hash1b);
        assertThat(hash1a).isNotEqualTo(token1);
    }

    @Test
    void construyeCookiesHttpOnlyConFlagsEsperadosYLimpieza() {
        RefreshTokenService service = new RefreshTokenService(
                Mockito.mock(RefreshTokenRepository.class),
                Mockito.mock(UsuarioRepository.class),
                new RefreshTokenProperties(14, "refresh_token", true, "Strict"));

        ResponseCookie cookie = service.buildRefreshCookie("raw-secret-value");
        assertThat(cookie.getName()).isEqualTo("refresh_token");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Strict");
        assertThat(cookie.getPath()).isEqualTo("/api/auth");
        assertThat(cookie.getMaxAge().getSeconds()).isEqualTo(14L * 24L * 60L * 60L);

        ResponseCookie cleared = service.buildClearRefreshCookie();
        assertThat(cleared.getValue()).isEmpty();
        assertThat(cleared.isHttpOnly()).isTrue();
        assertThat(cleared.getPath()).isEqualTo("/api/auth");
        assertThat(cleared.getMaxAge().getSeconds()).isZero();
    }

    @Test
    void rechazaConfiguracionInvalida() {
        RefreshTokenRepository repo = Mockito.mock(RefreshTokenRepository.class);
        UsuarioRepository users = Mockito.mock(UsuarioRepository.class);

        assertThatThrownBy(() -> new RefreshTokenService(repo, users,
                new RefreshTokenProperties(0, "refresh_token", false, "Lax")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenService(repo, users,
                new RefreshTokenProperties(14, " ", false, "Lax")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenService(repo, users,
                new RefreshTokenProperties(14, "refresh_token", false, "Invalid")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenService(repo, users,
                new RefreshTokenProperties(14, "refresh_token", false, "None")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
