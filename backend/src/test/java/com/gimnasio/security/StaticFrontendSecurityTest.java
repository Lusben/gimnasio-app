package com.gimnasio.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@TestPropertySource(properties = "spring.web.resources.static-locations=classpath:/test-static/")
class StaticFrontendSecurityTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Test
    void permitsReadOnlyRequestsToSpaEntryPointAndAssets() throws Exception {
        // Real embedded Tomcat executes WelcomePageHandlerMapping's internal FORWARD to /index.html.
        HttpResponse<String> rootGet = send("GET", "/", null);
        assertThat(rootGet.statusCode()).isEqualTo(200);
        assertThat(rootGet.body()).contains("Gimnasio Test SPA");

        HttpResponse<String> rootHead = send("HEAD", "/", null);
        assertThat(rootHead.statusCode()).isEqualTo(200);

        HttpResponse<String> indexGet = send("GET", "/index.html", null);
        assertThat(indexGet.statusCode()).isEqualTo(200);
        assertThat(indexGet.body()).contains("Gimnasio Test SPA");

        HttpResponse<String> indexHead = send("HEAD", "/index.html", null);
        assertThat(indexHead.statusCode()).isEqualTo(200);

        HttpResponse<String> assetGet = send("GET", "/assets/app.js", null);
        assertThat(assetGet.statusCode()).isEqualTo(200);
        assertThat(assetGet.body()).contains("console.log(\"ok\");");

        HttpResponse<String> assetHead = send("HEAD", "/assets/app.js", null);
        assertThat(assetHead.statusCode()).isEqualTo(200);

        HttpResponse<String> faviconGet = send("GET", "/favicon.ico", null);
        assertThat(faviconGet.statusCode()).isEqualTo(404);

        HttpResponse<String> faviconHead = send("HEAD", "/favicon.ico", null);
        assertThat(faviconHead.statusCode()).isEqualTo(404);
    }

    @Test
    void rejectsDisallowedMethodsUnknownRoutesAndTraversalWhenUnauthenticated() throws Exception {
        for (String method : new String[] {"POST", "PUT", "DELETE", "PATCH"}) {
            assertThat(send(method, "/", null).statusCode())
                    .as("%s /", method)
                    .isEqualTo(401);
        }
        assertThat(send("POST", "/index.html", null).statusCode()).isEqualTo(401);
        assertThat(send("POST", "/assets/app.js", null).statusCode()).isEqualTo(401);

        assertThat(send("GET", "/secret", null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/actuator/env", null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/api/rutinas", null).statusCode()).isEqualTo(401);

        for (String probe : new String[] {"/assets/%2e%2e/application.yml", "/assets/..%2fapplication.yml"}) {
            HttpResponse<String> response = send("GET", probe, null);
            assertThat(response.statusCode())
                    .as("GET %s", probe)
                    .isBetween(400, 499);
            assertThat(response.body())
                    .doesNotContain("JWT_SECRET")
                    .doesNotContain("gimnasio-backend");
        }
    }

    @Test
    void rejectsDisallowedMethodsAndUnknownRoutesWhenAuthenticated() throws Exception {
        String email = "static-sec-" + UUID.randomUUID() + "@gimnasio.local";
        HttpRequest registerRequest = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl() + "/api/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {
                          "email": "%s",
                          "nombre": "Atleta Test",
                          "password": "password123"
                        }
                        """.formatted(email)))
                .build();
        HttpResponse<String> registerResponse = httpClient.send(
                registerRequest, HttpResponse.BodyHandlers.ofString());
        assertThat(registerResponse.statusCode()).isEqualTo(201);
        String bearer = "Bearer " + objectMapper.readTree(registerResponse.body()).get("accessToken").asText();

        for (String method : new String[] {"POST", "PUT", "DELETE", "PATCH"}) {
            assertThat(send(method, "/", bearer).statusCode())
                    .as("%s / with Bearer", method)
                    .isEqualTo(403);
        }
        assertThat(send("POST", "/index.html", bearer).statusCode()).isEqualTo(403);
        assertThat(send("POST", "/assets/app.js", bearer).statusCode()).isEqualTo(403);

        assertThat(send("GET", "/secret", bearer).statusCode()).isEqualTo(403);
        assertThat(send("GET", "/actuator/env", bearer).statusCode()).isEqualTo(403);
    }

    private HttpResponse<String> send(String method, String path, String authorization)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl() + path))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (authorization != null) {
            builder.header("Authorization", authorization);
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + port;
    }
}
