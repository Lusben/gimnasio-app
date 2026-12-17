package com.gimnasio.common;

import org.springframework.stereotype.Component;

/**
 * Provides the active user id for the current request.
 * Stage 1 uses the seeded demo user (id = 1); Stage 3 replaces this with Spring Security.
 */
@Component
public class CurrentUserProvider {

    public static final long DEMO_USER_ID = 1L;

    public Long getCurrentUserId() {
        return DEMO_USER_ID;
    }
}
