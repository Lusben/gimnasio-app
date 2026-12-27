package com.gimnasio.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gimnasio.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RefreshTokenConcurrencyIntegrationTest {

    private static final int TIMEOUT_SECONDS = 10;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactions;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private UsuarioRepository users;

    @MockitoSpyBean
    private PasswordEncoder passwordEncoder;

    @ParameterizedTest
    @EnumSource(Revocation.class)
    void rotationCannotLeaveAUsableSuccessorAfterRevocation(Revocation revocation) throws Exception {
        String email = "refresh-" + UUID.randomUUID() + "@gimnasio.local";
        Session original = register(email);
        Session sibling = login(email);
        CountDownLatch allowRotationCommit = new CountDownLatch(1);
        CompletableFuture<Integer> rotationPid = new CompletableFuture<>();

        try (ExecutorService requests = Executors.newFixedThreadPool(2)) {
            Future<Cookie> rotation = requests.submit(() -> new TransactionTemplate(transactions).execute(tx -> {
                try {
                    Cookie successor = refresh(original.refreshCookie(), original.csrf())
                            .andExpect(status().isOk()).andReturn().getResponse().getCookie("refresh_token");
                    assertThat(successor).isNotNull();
                    assertThat(successor.getValue()).isNotEqualTo(original.refreshCookie().getValue());
                    // Hold a successful rotation just before commit, with its changes visible only to itself.
                    entityManager.flush();
                    rotationPid.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                    assertThat(allowRotationCommit.await(2 * TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
                    return successor;
                } catch (Exception | AssertionError e) {
                    rotationPid.completeExceptionally(e);
                    throw new IllegalStateException("Could not stage rotation", e);
                }
            }));

            Future<?> revoke;
            try {
                int pid = rotationPid.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                revoke = requests.submit(() -> mockMvc.perform(revocationRequest(revocation, original))
                        .andExpect(status().isNoContent()).andReturn());
                awaitBlockedBy(pid, revoke);
            } finally {
                allowRotationCommit.countDown();
            }

            Cookie successor = rotation.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            revoke.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            // Check the successor first; replaying the original would itself revoke the family.
            refresh(successor, original.csrf()).andExpect(status().isUnauthorized());
            refresh(original.refreshCookie(), original.csrf()).andExpect(status().isUnauthorized());
            refresh(sibling.refreshCookie(), sibling.csrf()).andExpect(
                    revocation == Revocation.LOGOUT ? status().isOk() : status().isUnauthorized());
        }
    }

    @Test
    void passwordChangeDoesNotHoldTheUserRowDuringEitherBCryptOperation() throws Exception {
        String email = "pwd-bcrypt-" + UUID.randomUUID() + "@gimnasio.local";
        Session original = register(email);
        Long userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        var probe = new TransactionTemplate(transactions);
        probe.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Runnable assertUserUnlocked = () -> probe.executeWithoutResult(tx ->
                assertThat(jdbc.queryForObject("SELECT id FROM usuarios WHERE id = ? FOR UPDATE NOWAIT",
                        Long.class, userId)).isEqualTo(userId));

        doAnswer(call -> {
            assertUserUnlocked.run();
            return call.callRealMethod();
        }).when(passwordEncoder).matches(eq("password123"), anyString());
        doAnswer(call -> {
            assertUserUnlocked.run();
            return call.callRealMethod();
        }).when(passwordEncoder).encode("newPassword456");

        mockMvc.perform(revocationRequest(Revocation.PASSWORD_CHANGE, original))
                .andExpect(status().isNoContent());
        // Neither instrumented BCrypt check may be bypassed.
        verify(passwordEncoder).matches(eq("password123"), anyString());
        verify(passwordEncoder).encode("newPassword456");
    }

    @ParameterizedTest
    @EnumSource(PasswordContender.class)
    void rejectsStalePasswordAfterWaitingForCommittedPasswordChange(PasswordContender contender) throws Exception {
        String email = "pwd-stale-" + UUID.randomUUID() + "@gimnasio.local";
        Session original = register(email);
        CountDownLatch allowChangeCommit = new CountDownLatch(1);
        CompletableFuture<Integer> changePid = new CompletableFuture<>();

        try (ExecutorService requests = Executors.newFixedThreadPool(2)) {
            Future<?> change = requests.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                try {
                    mockMvc.perform(revocationRequest(Revocation.PASSWORD_CHANGE, original))
                            .andExpect(status().isNoContent());
                    entityManager.flush();
                    changePid.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                    assertThat(allowChangeCommit.await(2 * TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
                } catch (Exception | AssertionError e) {
                    changePid.completeExceptionally(e);
                    throw new IllegalStateException("Could not stage password change", e);
                }
            }));

            Future<MvcResult> stale;
            try {
                int pid = changePid.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                stale = requests.submit(() -> mockMvc.perform(switch (contender) {
                    case LOGIN -> loginRequest(email, "password123");
                    case PASSWORD_CHANGE -> passwordChangeRequest(original, "competingPassword789");
                }).andReturn());
                // The contender must reach its lock before the new hash can become visible.
                awaitBlockedBy(pid, stale);
            } finally {
                allowChangeCommit.countDown();
            }
            change.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            var response = stale.get(TIMEOUT_SECONDS, TimeUnit.SECONDS).getResponse();
            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(response.getCookie("refresh_token")).isNull();
            mockMvc.perform(loginRequest(email, "newPassword456")).andExpect(status().isOk());
        }
    }

    private void awaitBlockedBy(int blockerPid, Future<?> contender) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(TIMEOUT_SECONDS).toNanos();
        do {
            if (contender.isDone()) {
                contender.get();
                fail("Contending request completed before the lock holder committed");
            }
            if (Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                        WHERE datname = current_database() AND ? = ANY(pg_blocking_pids(pid)))
                    """, Boolean.class, blockerPid))) {
                return;
            }
        } while (System.nanoTime() < deadline);
        fail("PostgreSQL did not report the request waiting for the lock holder");
    }

    private MockHttpServletRequestBuilder revocationRequest(Revocation revocation, Session session) {
        return switch (revocation) {
            case LOGOUT -> post("/api/auth/logout")
                    .cookie(session.refreshCookie(), session.csrf())
                    .header("X-XSRF-TOKEN", session.csrf().getValue());
            case PASSWORD_CHANGE -> passwordChangeRequest(session, "newPassword456");
        };
    }

    private MockHttpServletRequestBuilder passwordChangeRequest(Session session, String newPassword) {
        return patch("/api/auth/me/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"passwordActual": "password123", "passwordNueva": "%s"}
                        """.formatted(newPassword));
    }

    private ResultActions refresh(Cookie refreshCookie, Cookie csrf) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
                .cookie(refreshCookie, csrf)
                .header("X-XSRF-TOKEN", csrf.getValue()));
    }

    private Session register(String email) throws Exception {
        return session(mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "nombre": "Concurrent refresh", "password": "password123"}
                        """.formatted(email))).andExpect(status().isCreated()));
    }

    private Session login(String email) throws Exception {
        return session(mockMvc.perform(loginRequest(email, "password123")).andExpect(status().isOk()));
    }

    private MockHttpServletRequestBuilder loginRequest(String email, String password) {
        return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}
                        """.formatted(email, password));
    }

    private Session session(ResultActions result) throws Exception {
        var response = result.andReturn().getResponse();
        Cookie refreshCookie = response.getCookie("refresh_token");
        Cookie csrf = response.getCookie("XSRF-TOKEN");
        assertThat(refreshCookie).isNotNull();
        assertThat(csrf).isNotNull();
        String accessToken = objectMapper.readTree(response.getContentAsString()).get("accessToken").asText();
        return new Session(refreshCookie, csrf, accessToken);
    }

    private enum Revocation { LOGOUT, PASSWORD_CHANGE }

    private enum PasswordContender { LOGIN, PASSWORD_CHANGE }

    private record Session(Cookie refreshCookie, Cookie csrf, String accessToken) {
    }
}
