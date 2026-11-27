package ru.promoit.shortlink.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ShortLink(
        String code,
        String originalUrl,
        UUID ownerId,
        Integer clickLimit,
        int clickCount,
        Instant createdAt,
        Instant expiresAt
) {

    public ShortLink {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(originalUrl, "originalUrl");
        Objects.requireNonNull(ownerId, "ownerId");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (code.isBlank()) {
            throw new IllegalArgumentException("code must not be blank");
        }
        if (clickCount < 0) {
            throw new IllegalArgumentException("clickCount must be >= 0");
        }
        if (clickLimit != null && clickLimit < 1) {
            throw new IllegalArgumentException("clickLimit must be >= 1");
        }
    }

    public boolean limitReached() {
        return clickLimit != null && clickCount >= clickLimit;
    }

    public boolean expired(Instant now) {
        Objects.requireNonNull(now, "now");
        return !expiresAt.isAfter(now);
    }

    public ShortLink withClickCount(int clickCount) {
        return new ShortLink(code, originalUrl, ownerId, clickLimit, clickCount, createdAt, expiresAt);
    }

    public ShortLink withClickLimit(Integer clickLimit) {
        return new ShortLink(code, originalUrl, ownerId, clickLimit, clickCount, createdAt, expiresAt);
    }
}
