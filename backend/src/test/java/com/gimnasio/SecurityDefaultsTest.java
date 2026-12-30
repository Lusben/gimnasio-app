package com.gimnasio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.AbstractEnvironment;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.io.ClassPathResource;

class SecurityDefaultsTest {

    @Test
    void requiresJwtSecretAndDisablesDemoAccountsWithoutEnvironmentOverrides() throws IOException {
        ConfigurableEnvironment environment = environmentWith(Map.of());

        assertThatThrownBy(() -> environment.getRequiredProperty("app.security.jwt.secret"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JWT_SECRET");
        assertThat(Binder.get(environment).bind("app.dev-seed.enabled", Boolean.class).get())
                .isFalse();
    }

    @Test
    void bindsServerPortWithRealSpringBootEnvironmentPrecedence() throws IOException {
        assertThat(bindServerPort(Map.of())).isEqualTo(8080);
        assertThat(bindServerPort(Map.of("PORT", "10000"))).isEqualTo(10000);
        assertThat(bindServerPort(Map.of("SERVER_PORT", "9090"))).isEqualTo(9090);
        // Spring Boot relaxed-binds SERVER_PORT directly to server.port ahead of YAML placeholders,
        // so SERVER_PORT must stay unset on Render for PORT to take effect.
        assertThat(bindServerPort(Map.of("PORT", "10000", "SERVER_PORT", "9090"))).isEqualTo(9090);
    }

    private int bindServerPort(Map<String, Object> env) throws IOException {
        return Binder.get(environmentWith(env)).bind("server.port", Integer.class).get();
    }

    private ConfigurableEnvironment environmentWith(Map<String, Object> env) throws IOException {
        ConfigurableEnvironment environment = new AbstractEnvironment() {};
        MutablePropertySources sources = environment.getPropertySources();
        sources.addFirst(new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, env));
        new YamlPropertySourceLoader().load("defaults", new ClassPathResource("application.yml"))
                .forEach(sources::addLast);
        ConfigurationPropertySources.attach(environment);
        return environment;
    }
}
