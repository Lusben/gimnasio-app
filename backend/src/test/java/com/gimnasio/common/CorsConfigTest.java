package com.gimnasio.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

class CorsConfigTest {

    @Test
    void recortaEspaciosYDescartaOrigenesVacios() {
        CorsConfig config = new CorsConfig(new String[]{
                " http://localhost:5173 ",
                " http://localhost:3000 ",
                "   "
        });

        TestableCorsRegistry registry = new TestableCorsRegistry();
        config.addCorsMappings(registry);

        CorsConfiguration cors = registry.getRegistered().get("/api/**");
        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOrigins())
                .containsExactly("http://localhost:5173", "http://localhost:3000");
    }

    private static final class TestableCorsRegistry extends CorsRegistry {
        Map<String, CorsConfiguration> getRegistered() {
            return super.getCorsConfigurations();
        }
    }
}
