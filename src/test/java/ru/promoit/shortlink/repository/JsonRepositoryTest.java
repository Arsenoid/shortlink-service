package ru.promoit.shortlink.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.promoit.shortlink.model.Notification;
import ru.promoit.shortlink.model.NotificationType;
import ru.promoit.shortlink.model.ShortLink;
import ru.promoit.shortlink.model.User;

import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void storesUsersLinksAndNotificationsSeparately() {
        JsonDatabase database = database();
        UserRepository users = new JsonUserRepository(database);
        ShortLinkRepository links = new JsonShortLinkRepository(database);
        NotificationRepository notifications = new JsonNotificationRepository(database);

        UUID firstOwner = UUID.randomUUID();
        UUID secondOwner = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-27T10:00:00Z");
        users.save(new User(firstOwner, now));
        users.save(new User(secondOwner, now));

        String url = "https://www.baeldung.com/java-9-http-client";
        links.save(link("aaaaaa", url, firstOwner, 2, now));
        links.save(link("bbbbbb", url, secondOwner, null, now));

        notifications.save(new Notification(
                UUID.randomUUID(),
                firstOwner,
                NotificationType.LIMIT_REACHED,
                "aaaaaa",
                "Лимит переходов исчерпан",
                now,
                false
        ));

        assertEquals(firstOwner, users.findById(firstOwner).orElseThrow().id());
        assertEquals(2, links.findAll().size());
        assertEquals(1, links.findByOwnerId(firstOwner).size());
        ShortLink unlimited = links.findByCode("bbbbbb").orElseThrow();
        assertEquals("bbbbbb", unlimited.code());
        assertNull(unlimited.clickLimit());
        assertEquals(1, notifications.findByUserId(firstOwner).size());
        assertEquals(0, notifications.findByUserId(secondOwner).size());
    }

    @Test
    void deleteRemovesLinkAndKeepsNotification() {
        JsonDatabase database = database();
        ShortLinkRepository links = new JsonShortLinkRepository(database);
        NotificationRepository notifications = new JsonNotificationRepository(database);
        UUID owner = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-27T10:00:00Z");
        links.save(link("aaaaaa", "https://example.com", owner, 1, now));
        notifications.save(new Notification(
                UUID.randomUUID(),
                owner,
                NotificationType.EXPIRED,
                "aaaaaa",
                "Срок ссылки истёк",
                now,
                false
        ));

        links.deleteByCode("aaaaaa");

        assertTrue(links.findByCode("aaaaaa").isEmpty());
        assertEquals(1, notifications.findByUserId(owner).size());
    }

    @Test
    void saveReplacesLinkWithTheSameCode() {
        JsonDatabase database = database();
        ShortLinkRepository links = new JsonShortLinkRepository(database);
        UUID owner = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-27T10:00:00Z");
        ShortLink created = link("aaaaaa", "https://example.com", owner, 3, now);
        links.save(created);

        links.save(created.withClickCount(2));

        ShortLink stored = links.findByCode("aaaaaa").orElseThrow();
        assertEquals(2, stored.clickCount());
        assertEquals(1, links.findAll().size());
    }

    @Test
    void dataSurvivesNewDatabaseOnTheSameFile() {
        Path file = tempDir.resolve("store.json");
        UUID owner = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-27T10:00:00Z");
        new JsonUserRepository(new JsonDatabase(file)).save(new User(owner, now));

        User loaded = new JsonUserRepository(new JsonDatabase(file)).findById(owner).orElseThrow();

        assertEquals(owner, loaded.id());
        assertEquals(now, loaded.createdAt());
    }

    private JsonDatabase database() {
        return new JsonDatabase(tempDir.resolve("store.json"));
    }

    private static ShortLink link(String code, String url, UUID owner, Integer limit, Instant createdAt) {
        return new ShortLink(code, url, owner, limit, 0, createdAt, createdAt.plusSeconds(86_400));
    }
}
