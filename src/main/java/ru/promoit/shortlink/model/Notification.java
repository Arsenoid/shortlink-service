package ru.promoit.shortlink.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record Notification(
        UUID id,
        UUID userId,
        NotificationType type,
        String shortCode,
        String message,
        Instant createdAt,
        boolean read
) {

    public Notification {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(shortCode, "shortCode");
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(createdAt, "createdAt");
    }

    public Notification markRead() {
        return new Notification(id, userId, type, shortCode, message, createdAt, true);
    }
}
