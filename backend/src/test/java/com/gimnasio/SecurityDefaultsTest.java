package com.gimnasio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;

class SecurityDefaultsTest {

    @Test
    void requiresJwtSecretAndDisablesDemoAccountsWithoutEnvironmentOverrides() throws IOException {
        var sources = new MutablePropertySources();
        new YamlPropertySourceLoader().load("defaults", new ClassPathResource("application.yml"))
                .forEach(sources::addLast);
        var defaults = new PropertySourcesPropertyResolver(sources);

        assertThatThrownBy(() -> defaults.getRequiredProperty("app.security.jwt.secret"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JWT_SECRET");
        assertThat(defaults.getRequiredProperty("app.dev-seed.enabled", Boolean.class)).isFalse();
    }
}
