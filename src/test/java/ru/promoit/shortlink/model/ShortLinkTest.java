package ru.promoit.shortlink.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShortLinkTest {

    @Test
    void limitIsReachedWhenClickCountReachesIt() {
        ShortLink link = sample(3, 3);

        assertTrue(link.limitReached());
        assertFalse(link.withClickCount(2).limitReached());
    }

    @Test
    void missingLimitDoesNotBlockClicks() {
        assertFalse(sample(null, 100).limitReached());
    }

    @Test
    void linkExpiresAtExactDeadline() {
        Instant createdAt = Instant.parse("2026-11-27T10:00:00Z");
        Instant expiresAt = createdAt.plusSeconds(60);
        ShortLink link = new ShortLink(
                "3DZHeG",
                "https://www.baeldung.com/java-9-http-client",
                UUID.randomUUID(),
                5,
                0,
                createdAt,
                expiresAt
        );

        assertFalse(link.expired(expiresAt.minusMillis(1)));
        assertTrue(link.expired(expiresAt));
    }

    private static ShortLink sample(Integer limit, int clicks) {
        Instant createdAt = Instant.parse("2026-11-27T10:00:00Z");
        return new ShortLink(
                "3DZHeG",
                "https://www.baeldung.com/java-9-http-client",
                UUID.randomUUID(),
                limit,
                clicks,
                createdAt,
                createdAt.plusSeconds(3600)
        );
    }
}
