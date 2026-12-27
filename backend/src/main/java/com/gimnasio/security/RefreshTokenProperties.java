package com.gimnasio.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security.refresh")
public record RefreshTokenProperties(
        long expirationDays,
        String cookieName,
        boolean cookieSecure,
        String cookieSameSite
) {
}
