package ru.promoit.shortlink.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.promoit.shortlink.model.Notification;
import ru.promoit.shortlink.model.NotificationType;
import ru.promoit.shortlink.model.ShortLink;
import ru.promoit.shortlink.redirect.UrlRedirector;
import ru.promoit.shortlink.repository.JsonDatabase;
import ru.promoit.shortlink.repository.JsonNotificationRepository;
import ru.promoit.shortlink.repository.JsonShortLinkRepository;
import ru.promoit.shortlink.repository.JsonUserRepository;
import ru.promoit.shortlink.repository.NotificationRepository;
import ru.promoit.shortlink.repository.ShortLinkRepository;
import ru.promoit.shortlink.repository.UserRepository;
import ru.promoit.shortlink.shortcode.ShortCodeGenerator;

import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClickLimitTest {

    private static final String URL = "https://www.baeldung.com/java-9-http-client";
    private static final Instant NOW = Instant.parse("2026-11-28T09:00:00Z");
    private static final Duration TTL = Duration.ofHours(24);

    @TempDir
    Path tempDir;

    @Test
    void clicksOpenTheUrlUntilTheLimitAndThenStop() {
        RecordingRedirector redirector = new RecordingRedirector();
        ShortLinkService service = service(tempDir.resolve("user.id"), redirector);
        CreatedLink created = service.create(URL, 2);
        NotificationRepository notifications = notifications();

        ShortLink first = service.open(created.link().code());
        assertEquals(1, first.clickCount());
        assertEquals(List.of(URI.create(URL)), redirector.opened);
        assertTrue(notifications.findByUserId(created.owner().id()).isEmpty());

        ShortLink second = service.open("clck.ru/" + created.link().code());
        assertEquals(2, second.clickCount());
        assertEquals(2, redirector.opened.size());

        List<Notification> notices = notifications.findByUserId(created.owner().id());
        assertEquals(1, notices.size());
        assertEquals(NotificationType.LIMIT_REACHED, notices.get(0).type());
        assertEquals(created.link().code(), notices.get(0).shortCode());
        assertTrue(notices.get(0).message().contains("Создайте новую ссылку"));

        IllegalStateException blocked = assertThrows(
                IllegalStateException.class,
                () -> service.open("https://clck.ru/" + created.link().code())
        );
        assertTrue(blocked.getMessage().contains("Лимит переходов исчерпан"));
        assertEquals(2, redirector.opened.size());
        assertEquals(1, notifications.findByUserId(created.owner().id()).size());
    }

    @Test
    void missingLimitNeverNotifies() {
        RecordingRedirector redirector = new RecordingRedirector();
        ShortLinkService service = service(tempDir.resolve("user.id"), redirector);
        CreatedLink created = service.create(URL, null);

        service.open(created.link().code());
        service.open(created.link().code());
        ShortLink last = service.open(created.link().code());

        assertEquals(3, last.clickCount());
        assertEquals(3, redirector.opened.size());
        assertTrue(notifications().findByUserId(created.owner().id()).isEmpty());
    }

    @Test
    void onlyOwnerCanChangeTheClickLimit() {
        ShortLinkService owner = service(tempDir.resolve("owner.id"), uri -> {
        });
        CreatedLink created = owner.create(URL, 5);
        owner.open(created.link().code());

        ShortLink updated = owner.changeClickLimit(created.link().code(), 3);
        assertEquals(3, updated.clickLimit());
        assertEquals(1, updated.clickCount());

        ShortLinkService stranger = service(tempDir.resolve("stranger.id"), uri -> {
        });
        assertThrows(AccessDeniedException.class, () -> stranger.changeClickLimit(created.link().code(), 1));

        ShortLink stored = links().findByCode(created.link().code()).orElseThrow();
        assertEquals(3, stored.clickLimit());
        assertEquals(1, stored.clickCount());
    }

    private ShortLinkService service(Path userIdFile, UrlRedirector redirector) {
        JsonDatabase database = new JsonDatabase(tempDir.resolve("store.json"));
        UserRepository users = new JsonUserRepository(database);
        ShortLinkRepository linkRepository = new JsonShortLinkRepository(database);
        NotificationRepository notifications = new JsonNotificationRepository(database);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        return new ShortLinkService(
                new UserService(users, userIdFile, clock),
                linkRepository,
                notifications,
                new ExpirationService(linkRepository, notifications, clock, "clck.ru/"),
                new ShortCodeGenerator(linkRepository),
                redirector,
                TTL,
                "clck.ru/",
                clock
        );
    }

    private NotificationRepository notifications() {
        return new JsonNotificationRepository(new JsonDatabase(tempDir.resolve("store.json")));
    }

    private ShortLinkRepository links() {
        return new JsonShortLinkRepository(new JsonDatabase(tempDir.resolve("store.json")));
    }

    private static final class RecordingRedirector implements UrlRedirector {
        private final List<URI> opened = new ArrayList<>();

        @Override
        public void open(URI uri) {
            opened.add(uri);
        }
    }
}
