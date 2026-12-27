package com.gimnasio.security;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gimnasio.usuario.Rol;
import com.gimnasio.usuario.Usuario;
import com.gimnasio.usuario.UsuarioRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class SecurityAuthIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void mismaRutaSinYConTokenBearerYValidacionDeCredenciales() throws Exception {
        // Without token -> 401 ProblemDetail JSON
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/rutinas"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));

        // Invalid token -> 401
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer token.invalido.aqui"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));

        String email = "auth-" + UUID.randomUUID() + "@gimnasio.local";

        // Register -> 201 with Bearer JWT and USER role
        String registerJson = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "nombre": "Atleta Demo",
                                  "password": "password123"
                                }
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.usuario.email").value(email))
                .andExpect(jsonPath("$.usuario.rol").value("USER"))
                .andReturn().getResponse().getContentAsString();
        long userId = objectMapper.readTree(registerJson).get("usuario").get("id").asLong();

        // Duplicate email -> 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "nombre": "Duplicado",
                                  "password": "password123"
                                }
                                """.formatted(email)))
                .andExpect(status().isConflict());

        // Login wrong password -> 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "wrong-password"
                                }
                                """.formatted(email)))
                .andExpect(status().isUnauthorized());

        // Login valid password -> 200
        String loginJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "password123"
                                }
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + objectMapper.readTree(loginJson).get("accessToken").asText();

        // Same routes with valid Bearer token -> 200
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.rol").value("USER"));

        mockMvc.perform(get("/api/rutinas")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void aislaRutinasYEjerciciosPersonalizadosEntreDosUsuarios() throws Exception {
        String bearerA = registerAndGetBearer("owner-a");
        String bearerB = registerAndGetBearer("owner-b");

        // User A creates a routine and a custom exercise
        String rutinaAJson = mockMvc.perform(post("/api/rutinas")
                        .header(HttpHeaders.AUTHORIZATION, bearerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "Rutina Privada A"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long rutinaAId = objectMapper.readTree(rutinaAJson).get("id").asLong();

        String customEjercicioName = "Ejercicio Privado A " + UUID.randomUUID();
        String ejercicioAJson = mockMvc.perform(post("/api/ejercicios")
                        .header(HttpHeaders.AUTHORIZATION, bearerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "%s"}
                                """.formatted(customEjercicioName)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long ejercicioAId = objectMapper.readTree(ejercicioAJson).get("id").asLong();

        mockMvc.perform(post("/api/rutinas/{id}/ejercicios", rutinaAId)
                        .header(HttpHeaders.AUTHORIZATION, bearerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ejercicioId": %d, "posicion": 1, "series": 3, "repeticiones": 10}
                                """.formatted(ejercicioAId)))
                .andExpect(status().isCreated());

        // User B creates their own routine
        String rutinaBJson = mockMvc.perform(post("/api/rutinas")
                        .header(HttpHeaders.AUTHORIZATION, bearerB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "Rutina B"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long rutinaBId = objectMapper.readTree(rutinaBJson).get("id").asLong();

        // User B does not see User A's routine in listing
        mockMvc.perform(get("/api/rutinas")
                        .header(HttpHeaders.AUTHORIZATION, bearerB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) rutinaBId)))
                .andExpect(jsonPath("$[*].id", not(hasItem((int) rutinaAId))));

        // User B cannot read, rename, or delete User A's routine
        mockMvc.perform(get("/api/rutinas/{id}", rutinaAId)
                        .header(HttpHeaders.AUTHORIZATION, bearerB))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/rutinas/{id}", rutinaAId)
                        .header(HttpHeaders.AUTHORIZATION, bearerB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "Intento Indebido"}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/rutinas/{id}", rutinaAId)
                        .header(HttpHeaders.AUTHORIZATION, bearerB))
                .andExpect(status().isNotFound());

        // User B does not see User A's custom exercise and cannot add it to their routine
        mockMvc.perform(get("/api/ejercicios")
                        .header(HttpHeaders.AUTHORIZATION, bearerB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", not(hasItem(customEjercicioName))));

        mockMvc.perform(post("/api/rutinas/{id}/ejercicios", rutinaBId)
                        .header(HttpHeaders.AUTHORIZATION, bearerB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ejercicioId": %d, "posicion": 1, "series": 3, "repeticiones": 10}
                                """.formatted(ejercicioAId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void rutaAdminExigeRolAdmin() throws Exception {
        // Without token -> 401
        mockMvc.perform(get("/api/admin/resumen"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));

        // With USER role -> 403 ProblemDetail JSON
        String userBearer = registerAndGetBearer("normal-user");
        mockMvc.perform(get("/api/admin/resumen")
                        .header(HttpHeaders.AUTHORIZATION, userBearer))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        // With ADMIN role -> 200 with numeric summary fields
        String adminEmail = "admin-" + UUID.randomUUID() + "@gimnasio.local";
        usuarioRepository.save(new Usuario(
                adminEmail,
                "Admin Test",
                passwordEncoder.encode("adminpass123"),
                Rol.ADMIN));

        String loginJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "adminpass123"
                                }
                                """.formatted(adminEmail)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String adminBearer = "Bearer " + objectMapper.readTree(loginJson).get("accessToken").asText();

        mockMvc.perform(get("/api/admin/resumen")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsuarios").isNumber())
                .andExpect(jsonPath("$.totalRutinas").isNumber())
                .andExpect(jsonPath("$.totalEjercicios").isNumber());
    }

    @Test
    void exponeHealthYEsquemaBearerEnOpenApiSinAutenticacion() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"));
    }

    @Test
    void cambiarPasswordValidaTokenYClaveActual() throws Exception {
        String email = "cambiar-password-" + UUID.randomUUID() + "@gimnasio.local";
        String password = "password123";
        String newPassword = "newPassword456";

        // 1. Without token -> 401 ProblemDetail JSON
        mockMvc.perform(patch("/api/auth/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "passwordActual": "%s",
                                  "passwordNueva": "%s"
                                }
                                """.formatted(password, newPassword)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));

        // Register user
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "nombre": "Test Cambiar Password",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isCreated());

        // Login to get token
        String loginJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + objectMapper.readTree(loginJson).get("accessToken").asText();

        // 2. Wrong current password -> 401
        mockMvc.perform(patch("/api/auth/me/password")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "passwordActual": "otraClave123",
                                  "passwordNueva": "%s"
                                }
                                """.formatted(newPassword)))
                .andExpect(status().isUnauthorized());

        // 3. Too short new password -> 400
        mockMvc.perform(patch("/api/auth/me/password")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "passwordActual": "%s",
                                  "passwordNueva": "123"
                                }
                                """.formatted(password)))
                .andExpect(status().isBadRequest());

        // 4. Change password with correct current password -> 204
        mockMvc.perform(patch("/api/auth/me/password")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "passwordActual": "%s",
                                  "passwordNueva": "%s"
                                }
                                """.formatted(password, newPassword)))
                .andExpect(status().isNoContent());

        // Attempt to login with old password should fail
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isUnauthorized());

        // Login with new password should succeed
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, newPassword)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString());
    }

    private String registerAndGetBearer(String prefix) throws Exception {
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
}
