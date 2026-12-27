package com.gimnasio.auth;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.gimnasio.auth.AuthService.AuthSessionResult;
import com.gimnasio.auth.dto.AuthResponse;
import com.gimnasio.auth.dto.CambiarPasswordRequest;
import com.gimnasio.auth.dto.LoginRequest;
import com.gimnasio.auth.dto.LogoutRequest;
import com.gimnasio.auth.dto.RegisterRequest;
import com.gimnasio.auth.dto.UsuarioResponse;
import com.gimnasio.security.InvalidCredentialsException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;
    private final ObjectReader logoutBodyReader;

    public AuthController(AuthService authService, RefreshTokenService refreshTokenService, ObjectMapper objectMapper) {
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
        this.logoutBodyReader = objectMapper.reader()
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
    }

    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirements
    public void csrf(@Parameter(hidden = true) CsrfToken csrfToken) {
        csrfToken.getToken();
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirements
    public AuthResponse register(
            @Valid @RequestBody RegisterRequest request,
            @Parameter(hidden = true) CsrfToken csrfToken,
            HttpServletResponse response) {
        csrfToken.getToken();
        AuthSessionResult session = authService.register(request);
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                refreshTokenService.buildRefreshCookie(session.refreshToken()).toString());
        return session.response();
    }

    @PostMapping("/login")
    @SecurityRequirements
    public AuthResponse login(
            @Valid @RequestBody LoginRequest request,
            @Parameter(hidden = true) CsrfToken csrfToken,
            HttpServletResponse response) {
        csrfToken.getToken();
        AuthSessionResult session = authService.login(request);
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                refreshTokenService.buildRefreshCookie(session.refreshToken()).toString());
        return session.response();
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(parameters = @Parameter(
            in = ParameterIn.HEADER,
            name = "X-XSRF-TOKEN",
            description = "Valor de la cookie XSRF-TOKEN para protección CSRF"))
    public AuthResponse refresh(
            @Parameter(hidden = true) CsrfToken csrfToken,
            HttpServletRequest request,
            HttpServletResponse response) {
        String rawRefreshToken = extractRefreshCookie(request);
        try {
            AuthSessionResult session = authService.refresh(rawRefreshToken);
            csrfToken.getToken();
            response.addHeader(
                    HttpHeaders.SET_COOKIE,
                    refreshTokenService.buildRefreshCookie(session.refreshToken()).toString());
            return session.response();
        } catch (InvalidCredentialsException ex) {
            response.addHeader(
                    HttpHeaders.SET_COOKIE,
                    refreshTokenService.buildClearRefreshCookie().toString());
            throw ex;
        }
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirements
    @Operation(parameters = @Parameter(
            in = ParameterIn.HEADER,
            name = "X-XSRF-TOKEN",
            description = "Valor de la cookie XSRF-TOKEN para protección CSRF"))
    public void logout(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = LogoutRequest.class)))
            @RequestBody(required = false) String body,
            HttpServletRequest request,
            HttpServletResponse response) {
        // Only an absent body opts into legacy cookie-based logout. JSON null is invalid.
        UUID sessionId = null;
        if (body != null) {
            try {
                sessionId = LogoutRequest.parse(body, logoutBodyReader).sessionId();
            } catch (JsonProcessingException | IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expected a JSON sessionId UUID", ex);
            }
        }
        if (authService.logout(extractRefreshCookie(request), sessionId)) {
            response.addHeader(
                    HttpHeaders.SET_COOKIE,
                    refreshTokenService.buildClearRefreshCookie().toString());
        }
    }

    @GetMapping("/me")
    public UsuarioResponse me() {
        return authService.me();
    }

    @PatchMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cambiarPassword(
            @Valid @RequestBody CambiarPasswordRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        String rawRefreshToken = extractRefreshCookie(httpRequest);
        boolean shouldClearCookie = authService.cambiarPassword(request, rawRefreshToken);
        if (shouldClearCookie) {
            response.addHeader(
                    HttpHeaders.SET_COOKIE,
                    refreshTokenService.buildClearRefreshCookie().toString());
        }
    }

    private String extractRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String cookieName = refreshTokenService.getCookieName();
        return Arrays.stream(cookies)
                .filter(cookie -> cookieName.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }
}
