package com.gimnasio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
class GimnasioApplicationTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoadsAndAppliesFlywayMigrations() {
        Integer usersCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM usuarios WHERE id = 1", Integer.class);
        Integer catalogExercisesCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ejercicios WHERE usuario_id IS NULL", Integer.class);

        assertThat(usersCount).isEqualTo(1);
        assertThat(catalogExercisesCount).isEqualTo(3);
    }
}
