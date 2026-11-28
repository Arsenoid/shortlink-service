package ru.promoit.shortlink.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.promoit.shortlink.repository.JsonDatabase;
import ru.promoit.shortlink.repository.JsonNotificationRepository;
import ru.promoit.shortlink.repository.JsonShortLinkRepository;
import ru.promoit.shortlink.repository.JsonUserRepository;
import ru.promoit.shortlink.repository.NotificationRepository;
import ru.promoit.shortlink.repository.ShortLinkRepository;
import ru.promoit.shortlink.repository.UserRepository;
import ru.promoit.shortlink.shortcode.ShortCodeGenerator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShortLinkServiceTest {

    private static final String URL = "https://www.baeldung.com/java-9-http-client";
    private static final Instant NOW = Instant.parse("2026-11-28T09:00:00Z");
    private static final Duration TTL = Duration.ofHours(24);

    @TempDir
    Path tempDir;

    @Test
    void firstCreateStoresUserAndLinkUntilConfiguredDeadline() throws Exception {
        Path userIdFile = tempDir.resolve("user.id");
        ShortLinkService service = service(userIdFile, clock(NOW));

        CreatedLink created = service.create(URL, 5);

        UUID storedId = UUID.fromString(Files.readString(userIdFile).trim());
        assertTrue(created.newUser());
        assertEquals(storedId, created.owner().id());
        assertEquals(NOW, created.owner().createdAt());
        assertEquals(storedId, created.link().ownerId());
        assertEquals(0, created.link().clickCount());
        assertEquals(5, created.link().clickLimit());
        assertEquals(NOW, created.link().createdAt());
        assertEquals(NOW.plus(TTL), created.link().expiresAt());
        assertEquals("clck.ru/" + created.link().code(), service.shortUrl(created.link()));
        assertTrue(created.link().code().matches("[0-9A-Za-z]{6}"));
    }

    @Test
    void nextLaunchKeepsTheSameUser() {
        Path userIdFile = tempDir.resolve("user.id");
        CreatedLink first = service(userIdFile, clock(NOW)).create(URL, null);

        CreatedLink second = service(userIdFile, clock(NOW.plusSeconds(3600))).create(URL, null);

        assertFalse(second.newUser());
        assertEquals(first.owner().id(), second.owner().id());
        assertEquals(NOW, second.owner().createdAt());
        assertEquals(0, second.link().clickCount());
        assertNotEquals(first.link().code(), second.link().code());
    }

    @Test
    void sameUrlReceivesDifferentCodesForDifferentUsers() {
        CreatedLink first = service(tempDir.resolve("first.id"), clock(NOW)).create(URL, null);
        CreatedLink second = service(tempDir.resolve("second.id"), clock(NOW)).create(URL, null);

        assertNotEquals(first.owner().id(), second.owner().id());
        assertEquals(URL, first.link().originalUrl());
        assertEquals(URL, second.link().originalUrl());
        assertNotEquals(first.link().code(), second.link().code());
    }

    @Test
    void rejectsEmptyAndNonHttpAddresses() {
        ShortLinkService service = service(tempDir.resolve("user.id"), clock(NOW));

        assertThrows(IllegalArgumentException.class, () -> service.create("  ", null));
        assertThrows(IllegalArgumentException.class, () -> service.create("not a url", null));
        assertThrows(IllegalArgumentException.class, () -> service.create("ftp://example.com", null));
    }

    private ShortLinkService service(Path userIdFile, Clock clock) {
        JsonDatabase database = new JsonDatabase(tempDir.resolve("store.json"));
        UserRepository users = new JsonUserRepository(database);
        ShortLinkRepository links = new JsonShortLinkRepository(database);
        NotificationRepository notifications = new JsonNotificationRepository(database);
        return new ShortLinkService(
                new UserService(users, userIdFile, clock),
                links,
                notifications,
                new ExpirationService(links, notifications, clock, "clck.ru/"),
                new ShortCodeGenerator(links),
                uri -> {
                },
                TTL,
                "clck.ru/",
                clock
        );
    }

    private static Clock clock(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }
}
