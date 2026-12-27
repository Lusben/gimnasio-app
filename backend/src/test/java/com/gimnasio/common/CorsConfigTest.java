package com.gimnasio.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

class CorsConfigTest {

    @Test
    void recortaEspaciosYDescartaOrigenesVaciosYWildcard() {
        CorsConfig config = new CorsConfig(new String[]{
                " http://localhost:5173 ",
                " http://localhost:3000 ",
                "   ",
                "*"
        });

        TestableCorsRegistry registry = new TestableCorsRegistry();
        config.addCorsMappings(registry);

        CorsConfiguration cors = registry.getRegistered().get("/api/**");
        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOrigins())
                .containsExactly("http://localhost:5173", "http://localhost:3000");
        assertThat(cors.getAllowCredentials()).isTrue();
        assertThat(cors.getAllowedHeaders())
                .containsExactly("Authorization", "Content-Type", "X-XSRF-TOKEN");

        CorsConfigurationSource source = config.corsConfigurationSource();
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/rutinas");
        CorsConfiguration securityCors = source.getCorsConfiguration(request);
        assertThat(securityCors).isNotNull();
        assertThat(securityCors.getAllowedOrigins())
                .containsExactly("http://localhost:5173", "http://localhost:3000");
        assertThat(securityCors.getAllowCredentials()).isTrue();
        assertThat(securityCors.getAllowedHeaders())
                .containsExactly("Authorization", "Content-Type", "X-XSRF-TOKEN");
    }

    private static final class TestableCorsRegistry extends CorsRegistry {
        Map<String, CorsConfiguration> getRegistered() {
            return super.getCorsConfigurations();
        }
    }
}
