package com.gimnasio.auth.dto;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectReader;
import java.util.UUID;
import java.util.regex.Pattern;

public record LogoutRequest(UUID sessionId) {

    private static final Pattern SESSION_ID = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    public static LogoutRequest parse(String body, ObjectReader reader) throws JsonProcessingException {
        JsonNode id = reader.readTree(body).path("sessionId");
        if (!id.isTextual() || !SESSION_ID.matcher(id.textValue()).matches()) {
            throw new IllegalArgumentException("sessionId must be a UUID");
        }
        return new LogoutRequest(UUID.fromString(id.textValue()));
    }
}
