package com.gimnasio.rutina;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RutinaFlujoLocalIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void crearRutinaAgregarEjercicioActualizarYConsultarEnPostgres() throws Exception {
        String bearer = registerAndGetBearerToken("flujo");

        // 1. Catalog exercises seeded by Flyway V2 are available
        String ejerciciosJson = mockMvc.perform(get("/api/ejercicios")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(3))))
                .andReturn().getResponse().getContentAsString();
        long ejercicioId = objectMapper.readTree(ejerciciosJson).get(0).get("id").asLong();

        // 2. Create routine
        String rutinaJson = mockMvc.perform(post("/api/rutinas")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "Empuje A"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.nombre").value("Empuje A"))
                .andReturn().getResponse().getContentAsString();
        long rutinaId = objectMapper.readTree(rutinaJson).get("id").asLong();

        // 3. Add exercise with 3x10
        String itemJson = mockMvc.perform(post("/api/rutinas/{id}/ejercicios", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "ejercicioId": %d,
                                  "posicion": 1,
                                  "series": 3,
                                  "repeticiones": 10,
                                  "pesoKg": 60.5,
                                  "descansoSegundos": 90,
                                  "notas": "Controlar la bajada"
                                }
                                """.formatted(ejercicioId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.series").value(3))
                .andExpect(jsonPath("$.repeticiones").value(10))
                .andExpect(jsonPath("$.pesoKg").value(60.5))
                .andReturn().getResponse().getContentAsString();
        long itemId = objectMapper.readTree(itemJson).get("id").asLong();

        // 4. Update item to 4x8 and verify persisted values on GET
        mockMvc.perform(patch("/api/rutinas/{id}/ejercicios/{itemId}", rutinaId, itemId)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "series": 4,
                                  "repeticiones": 8,
                                  "pesoKg": 65.0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series").value(4))
                .andExpect(jsonPath("$.repeticiones").value(8))
                .andExpect(jsonPath("$.pesoKg").value(65.0));

        mockMvc.perform(get("/api/rutinas/{id}", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Empuje A"))
                .andExpect(jsonPath("$.ejercicios", hasSize(1)))
                .andExpect(jsonPath("$.ejercicios[0].series").value(4))
                .andExpect(jsonPath("$.ejercicios[0].repeticiones").value(8))
                .andExpect(jsonPath("$.ejercicios[0].pesoKg").value(65.0));

        mockMvc.perform(patch("/api/rutinas/{id}/ejercicios/{itemId}", rutinaId, itemId)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"series": 5}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pesoKg").value(65.0))
                .andExpect(jsonPath("$.descansoSegundos").value(90))
                .andExpect(jsonPath("$.notas").value("Controlar la bajada"));

        mockMvc.perform(patch("/api/rutinas/{id}/ejercicios/{itemId}", rutinaId, itemId)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pesoKg": null, "descansoSegundos": null, "notas": null}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pesoKg").value(nullValue()))
                .andExpect(jsonPath("$.descansoSegundos").value(nullValue()))
                .andExpect(jsonPath("$.notas").value(nullValue()));

        mockMvc.perform(get("/api/rutinas/{id}", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios[0].series").value(5))
                .andExpect(jsonPath("$.ejercicios[0].pesoKg").value(nullValue()))
                .andExpect(jsonPath("$.ejercicios[0].descansoSegundos").value(nullValue()))
                .andExpect(jsonPath("$.ejercicios[0].notas").value(nullValue()));

        // 5. Remove item from routine
        mockMvc.perform(delete("/api/rutinas/{id}/ejercicios/{itemId}", rutinaId, itemId)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/rutinas/{id}", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios", hasSize(0)));
    }

    @Test
    void dosRutinasReutilizanMismoEjercicioSinAfectarse() throws Exception {
        String bearer = registerAndGetBearerToken("reutilizar");

        String customEjJson = mockMvc.perform(post("/api/ejercicios")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "Dominadas pronas"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Dominadas pronas"))
                .andReturn().getResponse().getContentAsString();
        long ejercicioId = objectMapper.readTree(customEjJson).get("id").asLong();

        long rutinaA = createRoutine(bearer, "Fuerza");
        long rutinaB = createRoutine(bearer, "Hipertrofia");

        mockMvc.perform(post("/api/rutinas/{id}/ejercicios", rutinaA)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ejercicioId": %d, "posicion": 1, "series": 5, "repeticiones": 5}
                                """.formatted(ejercicioId)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/rutinas/{id}/ejercicios", rutinaB)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ejercicioId": %d, "posicion": 1, "series": 3, "repeticiones": 12}
                                """.formatted(ejercicioId)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/rutinas/{id}", rutinaA)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios[0].series").value(5))
                .andExpect(jsonPath("$.ejercicios[0].repeticiones").value(5));

        mockMvc.perform(get("/api/rutinas/{id}", rutinaB)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios[0].series").value(3))
                .andExpect(jsonPath("$.ejercicios[0].repeticiones").value(12));
    }

    @Test
    void rechazaValoresInvalidosYExponeOpenApi() throws Exception {
        String bearer = registerAndGetBearerToken("validacion");
        long rutinaId = createRoutine(bearer, "Validacion");

        mockMvc.perform(post("/api/rutinas")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "   "}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/rutinas/{id}/ejercicios", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ejercicioId": 1, "posicion": 1, "series": 0, "repeticiones": -2, "pesoKg": -5}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/rutinas']").exists());
    }

    @Test
    void renombrarYEliminarRutina() throws Exception {
        String bearer = registerAndGetBearerToken("renombrar");
        long rutinaId = createRoutine(bearer, "Pierna Inicial");

        mockMvc.perform(patch("/api/rutinas/{id}", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "Pierna completa"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Pierna completa"));

        mockMvc.perform(get("/api/rutinas/{id}", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Pierna completa"));

        mockMvc.perform(patch("/api/rutinas/{id}", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "   "}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/rutinas/{id}", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/rutinas/{id}", rutinaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNotFound());
    }

    @Test
    void permiteCorsDesdeFrontendLocal() throws Exception {
        mockMvc.perform(options("/api/rutinas")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    private String registerAndGetBearerToken(String prefix) throws Exception {
        String email = prefix + "-" + UUID.randomUUID() + "@gimnasio.local";
        String body = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "nombre": "Test %s",
                                  "password": "password123"
                                }
                                """.formatted(email, prefix)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(body);
        return "Bearer " + node.get("accessToken").asText();
    }

    private long createRoutine(String bearer, String nombre) throws Exception {
        String body = mockMvc.perform(post("/api/rutinas")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "%s"}
                                """.formatted(nombre)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(body);
        return node.get("id").asLong();
    }
}
