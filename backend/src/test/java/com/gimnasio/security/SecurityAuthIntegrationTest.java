package com.gimnasio.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gimnasio.usuario.Rol;
import com.gimnasio.usuario.Usuario;
import com.gimnasio.usuario.UsuarioRepository;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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

    @Autowired
    private JdbcTemplate jdbc;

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
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.parameters").doesNotExist());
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

        // Register user and capture initial refresh cookie + XSRF cookie
        MvcResult registerResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "nombre": "Test Cambiar Password",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie refreshCookie = registerResult.getResponse().getCookie("refresh_token");
        Cookie xsrfCookie = registerResult.getResponse().getCookie("XSRF-TOKEN");
        assertThat(refreshCookie).isNotNull();
        assertThat(xsrfCookie).isNotNull();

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

        // Pre-change refresh token must also be revoked
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refreshCookie, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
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

    @Test
    void csrfEndpointEmiteCookieXsrfSinAutenticacion() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();

        Cookie xsrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();
        assertThat(xsrfCookie.getValue()).isNotBlank();
    }

    @Test
    void refreshRotaTokenYExigeCsrf() throws Exception {
        MvcResult loginResult = registerSession("refresh-csrf");
        Cookie refreshCookie1 = loginResult.getResponse().getCookie("refresh_token");
        Cookie xsrfCookie = loginResult.getResponse().getCookie("XSRF-TOKEN");

        assertThat(refreshCookie1).isNotNull();
        assertThat(refreshCookie1.isHttpOnly()).isTrue();
        assertThat(refreshCookie1.getPath()).isEqualTo("/api/auth");
        assertThat(xsrfCookie).isNotNull();

        long expiresIn = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("expiresInSeconds").asLong();
        assertThat(expiresIn).isEqualTo(900L);

        // Missing CSRF header -> 403 ProblemDetail JSON
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refreshCookie1, xsrfCookie))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        // Mismatched CSRF header -> 403 ProblemDetail JSON
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refreshCookie1, xsrfCookie)
                        .header("X-XSRF-TOKEN", "csrf-incorrecto"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        // Valid CSRF + refresh cookie -> 200 with rotated refresh cookie and new access token
        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refreshCookie1, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.expiresInSeconds").value(900))
                .andReturn();

        Cookie refreshCookie2 = refreshResult.getResponse().getCookie("refresh_token");
        assertThat(refreshCookie2).isNotNull();
        assertThat(refreshCookie2.isHttpOnly()).isTrue();
        assertThat(refreshCookie2.getValue()).isNotEqualTo(refreshCookie1.getValue());

        String newAccessToken = objectMapper.readTree(refreshResult.getResponse().getContentAsString())
                .get("accessToken").asText();
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccessToken))
                .andExpect(status().isOk());
    }

    @Test
    void reusoDeRefreshTokenRevocaTodaLaFamilia() throws Exception {
        MvcResult session = registerSession("refresh-reuse");
        Cookie rt1 = session.getResponse().getCookie("refresh_token");
        Cookie xsrf = session.getResponse().getCookie("XSRF-TOKEN");

        // Rotate RT1 -> RT2
        MvcResult rotatedResult = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(rt1, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andReturn();
        Cookie rt2 = rotatedResult.getResponse().getCookie("refresh_token");
        assertThat(rt2).isNotNull();

        // Replay old RT1 -> 401 and must revoke entire family (including RT2)
        MvcResult replayResult = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(rt1, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized())
                .andReturn();
        Cookie cleared = replayResult.getResponse().getCookie("refresh_token");
        assertThat(cleared).isNotNull();
        assertThat(cleared.getMaxAge()).isZero();

        // Legitimate RT2 is now revoked too -> 401
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(rt2, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutExigeCsrfYRevocaRefreshToken() throws Exception {
        MvcResult session = registerSession("logout-csrf");
        Cookie rt = session.getResponse().getCookie("refresh_token");
        Cookie xsrf = session.getResponse().getCookie("XSRF-TOKEN");

        // Missing CSRF -> 403
        mockMvc.perform(post("/api/auth/logout")
                        .cookie(rt, xsrf))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Valid CSRF -> 204 and clears cookie
        MvcResult logoutResult = mockMvc.perform(post("/api/auth/logout")
                        .cookie(rt, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie cleared = logoutResult.getResponse().getCookie("refresh_token");
        assertThat(cleared).isNotNull();
        assertThat(cleared.getMaxAge()).isZero();

        // Refresh after logout -> 401
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(rt, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutConSessionIdProtegeUnaSesionNuevaDelMismoUsuario() throws Exception {
        MvcResult original = registerSession("logout-family");
        JsonNode registered = objectMapper.readTree(original.getResponse().getContentAsString());
        String originalId = sessionId(registered);
        Cookie xsrf = original.getResponse().getCookie("XSRF-TOKEN");
        Cookie originalCookie = original.getResponse().getCookie("refresh_token");
        String email = registered.path("usuario").path("email").asText();
        MvcResult replacement = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123"}
                                """.formatted(email)))
                .andExpect(status().isOk()).andReturn();
        String replacementId = sessionId(objectMapper.readTree(replacement.getResponse().getContentAsString()));
        assertThat(replacementId).isNotEqualTo(originalId);
        Cookie replacementCookie = replacement.getResponse().getCookie("refresh_token");

        String oldIntent = """
                {"sessionId":"%s"}
                """.formatted(originalId);
        mockMvc.perform(targetedLogout(xsrf, oldIntent).cookie(originalCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(targetedLogout(xsrf, oldIntent).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mockMvc.perform(targetedLogout(xsrf, oldIntent).cookie(replacementCookie)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        // Neither a mismatched cookie nor a bare session ID can revoke a family.
        MvcResult rotated = mockMvc.perform(post("/api/auth/refresh").cookie(originalCookie, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sessionId").value(originalId)).andReturn();
        Cookie successor = rotated.getResponse().getCookie("refresh_token");
        assertThat(successor).isNotNull();
        assertThat(successor.getValue()).isNotEqualTo(originalCookie.getValue());

        // A request carrying the rotated-out cookie still targets the same family.
        Cookie cleared = mockMvc.perform(targetedLogout(xsrf, oldIntent).cookie(originalCookie)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent()).andReturn().getResponse().getCookie("refresh_token");
        assertThat(cleared).isNotNull();
        assertThat(cleared.getMaxAge()).isZero();
        mockMvc.perform(post("/api/auth/refresh").cookie(successor, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh").cookie(replacementCookie, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sessionId").value(replacementId));
    }

    @Test
    void logoutConFamiliaDistintaNoLimpiaNiRevoca() throws Exception {
        MvcResult session = registerSession("logout-mismatch");
        Cookie rt = session.getResponse().getCookie("refresh_token");
        Cookie xsrf = session.getResponse().getCookie("XSRF-TOKEN");
        String mismatch = "{\"sessionId\":\"00000000-0000-0000-0000-000000000000\"}";
        mockMvc.perform(targetedLogout(xsrf, mismatch).cookie(rt).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mockMvc.perform(post("/api/auth/refresh").cookie(rt, xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "{}", "null", "[]", " ", "{\"sessionId\":null}", "{\"sessionId\":42}",
            "{\"sessionId\":\"1-1-1-1-1\"}", "{\"sessionId\":\"00000000-0000-0000-0000-000000000000\"} {}",
            "{\"sessionId\":\"00000000-0000-0000-0000-000000000000\",\"sessionId\":\"00000000-0000-0000-0000-000000000000\"}"})
    void logoutRechazaCuerpoMalformadoSinRevocarCookie(String body) throws Exception {
        MvcResult session = registerSession("logout-invalid");
        Cookie rt = session.getResponse().getCookie("refresh_token");
        Cookie xsrf = session.getResponse().getCookie("XSRF-TOKEN");
        mockMvc.perform(targetedLogout(xsrf, body).cookie(rt).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isBadRequest()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mockMvc.perform(post("/api/auth/refresh").cookie(rt, xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk());
    }

    private String sessionId(JsonNode response) {
        String id = response.path("sessionId").asText();
        assertThat(id).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        return id;
    }

    private MockHttpServletRequestBuilder targetedLogout(Cookie xsrf, String body) {
        return post("/api/auth/logout").cookie(xsrf).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void refreshConcurrenteSoloPermiteUnaRotacionYRevocaLaFamilia() throws Exception {
        MvcResult session = registerSession("refresh-race");
        Cookie rt = session.getResponse().getCookie("refresh_token");
        Cookie xsrf = session.getResponse().getCookie("XSRF-TOKEN");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<MvcResult> f1 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/auth/refresh")
                                .cookie(rt, xsrf)
                                .header("X-XSRF-TOKEN", xsrf.getValue()))
                        .andReturn();
            });
            Future<MvcResult> f2 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/auth/refresh")
                                .cookie(rt, xsrf)
                                .header("X-XSRF-TOKEN", xsrf.getValue()))
                        .andReturn();
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            MvcResult r1 = f1.get(10, TimeUnit.SECONDS);
            MvcResult r2 = f2.get(10, TimeUnit.SECONDS);
            List<Integer> statuses = List.of(
                    r1.getResponse().getStatus(),
                    r2.getResponse().getStatus());
            assertThat(statuses).containsExactlyInAnyOrder(200, 401);

            MvcResult winner = r1.getResponse().getStatus() == 200 ? r1 : r2;
            Cookie rotatedCookie = winner.getResponse().getCookie("refresh_token");
            assertThat(rotatedCookie).isNotNull();

            // Because the second concurrent request observed the revoked token, the entire family is revoked.
            mockMvc.perform(post("/api/auth/refresh")
                            .cookie(rotatedCookie, xsrf)
                            .header("X-XSRF-TOKEN", xsrf.getValue()))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void cambiarPasswordNoBorraCookieActivaDeOtroUsuario() throws Exception {
        MvcResult sessionA = registerSession("pwd-owner-a");
        MvcResult sessionB = registerSession("pwd-owner-b");
        String bearerA = "Bearer " + objectMapper.readTree(sessionA.getResponse().getContentAsString())
                .get("accessToken").asText();
        Cookie refreshA = sessionA.getResponse().getCookie("refresh_token");
        Cookie xsrfA = sessionA.getResponse().getCookie("XSRF-TOKEN");
        Cookie refreshB = sessionB.getResponse().getCookie("refresh_token");
        Cookie xsrfB = sessionB.getResponse().getCookie("XSRF-TOKEN");

        MvcResult patchResult = mockMvc.perform(patch("/api/auth/me/password")
                        .header(HttpHeaders.AUTHORIZATION, bearerA)
                        .cookie(refreshB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "passwordActual": "password123",
                                  "passwordNueva": "nuevaClave123"
                                }
                                """))
                .andExpect(status().isNoContent())
                .andReturn();

        assertThat(patchResult.getResponse().getCookie("refresh_token")).isNull();

        // User A's own refresh token must be revoked.
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refreshA, xsrfA)
                        .header("X-XSRF-TOKEN", xsrfA.getValue()))
                .andExpect(status().isUnauthorized());

        // User B's active refresh token must remain valid.
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(refreshB, xsrfB)
                        .header("X-XSRF-TOKEN", xsrfB.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString());
    }

    @ParameterizedTest
    @EnumSource(PasswordCookie.class)
    void cambiarPasswordLimpiaCookieSiNoHayUnaActivaDeOtroUsuario(PasswordCookie kind) throws Exception {
        MvcResult owner = registerSession("pwd-cookie-owner");
        JsonNode ownerBody = objectMapper.readTree(owner.getResponse().getContentAsString());
        Cookie ownRefresh = owner.getResponse().getCookie("refresh_token");
        Cookie ownXsrf = owner.getResponse().getCookie("XSRF-TOKEN");
        Cookie supplied = switch (kind) {
            case OWN -> ownRefresh;
            case ABSENT -> null;
            case INVALID -> new Cookie("refresh_token", "unknown-token");
            case REVOKED, EXPIRED -> {
                MvcResult other = registerSession("pwd-cookie-other");
                Cookie otherRefresh = other.getResponse().getCookie("refresh_token");
                long otherId = objectMapper.readTree(other.getResponse().getContentAsString())
                        .path("usuario").path("id").asLong();
                // Inactive cookies belong to another user so the owner check cannot hide a bad state check.
                String sql = kind == PasswordCookie.REVOKED
                        ? "UPDATE refresh_tokens SET revocado_en = now() WHERE usuario_id = ?"
                        : "UPDATE refresh_tokens SET expira_en = now() - interval '1 hour' WHERE usuario_id = ?";
                assertThat(jdbc.update(sql, otherId)).isEqualTo(1);
                yield otherRefresh;
            }
        };

        var change = patch("/api/auth/me/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerBody.path("accessToken").asText())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"passwordActual":"password123","passwordNueva":"nuevaClave123"}
                        """);
        if (supplied != null) {
            change.cookie(supplied);
        }
        Cookie cleared = mockMvc.perform(change).andExpect(status().isNoContent())
                .andReturn().getResponse().getCookie("refresh_token");
        assertThat(cleared).isNotNull();
        assertThat(cleared.getValue()).isEmpty();
        assertThat(cleared.getMaxAge()).isZero();
        assertThat(cleared.getPath()).isEqualTo("/api/auth");
        mockMvc.perform(post("/api/auth/refresh").cookie(ownRefresh, ownXsrf)
                        .header("X-XSRF-TOKEN", ownXsrf.getValue()))
                .andExpect(status().isUnauthorized());
    }

    private enum PasswordCookie { OWN, ABSENT, INVALID, REVOKED, EXPIRED }

    @Test
    void loginSimultaneoConCambioDePasswordNoDejaSesionActivaConClaveVieja() throws Exception {
        String email = "pwd-login-race-" + UUID.randomUUID() + "@gimnasio.local";
        MvcResult initial = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "nombre": "Race User",
                                  "password": "password123"
                                }
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();

        String bearer = "Bearer " + objectMapper.readTree(initial.getResponse().getContentAsString())
                .get("accessToken").asText();
        Cookie xsrf = initial.getResponse().getCookie("XSRF-TOKEN");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<MvcResult> changePasswordFuture = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(patch("/api/auth/me/password")
                                .header(HttpHeaders.AUTHORIZATION, bearer)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "passwordActual": "password123",
                                          "passwordNueva": "nuevaClave123"
                                        }
                                        """))
                        .andReturn();
            });
            Future<MvcResult> oldLoginFuture = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "email": "%s",
                                          "password": "password123"
                                        }
                                        """.formatted(email)))
                        .andReturn();
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            MvcResult changeResult = changePasswordFuture.get(10, TimeUnit.SECONDS);
            MvcResult loginResult = oldLoginFuture.get(10, TimeUnit.SECONDS);

            assertThat(changeResult.getResponse().getStatus()).isEqualTo(204);
            int loginStatus = loginResult.getResponse().getStatus();
            assertThat(loginStatus).isIn(200, 401);

            if (loginStatus == 200) {
                Cookie issuedByOldLogin = loginResult.getResponse().getCookie("refresh_token");
                assertThat(issuedByOldLogin).isNotNull();
                // Any login committed before password change must have its refresh token revoked afterward.
                mockMvc.perform(post("/api/auth/refresh")
                                .cookie(issuedByOldLogin, xsrf)
                                .header("X-XSRF-TOKEN", xsrf.getValue()))
                        .andExpect(status().isUnauthorized());
            }
        }
    }

    private MvcResult registerSession(String prefix) throws Exception {
        String email = prefix + "-" + UUID.randomUUID() + "@gimnasio.local";
        return mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "nombre": "Test %s",
                                  "password": "password123"
                                }
                                """.formatted(email, prefix)))
                .andExpect(status().isCreated())
                .andReturn();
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
