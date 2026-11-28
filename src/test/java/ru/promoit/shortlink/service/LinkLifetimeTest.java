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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkLifetimeTest {

    private static final String URL = "https://www.baeldung.com/java-9-http-client";
    private static final Instant NOW = Instant.parse("2026-11-28T09:00:00Z");

    @TempDir
    Path tempDir;

    @Test
    void ttlComesFromConfigurationForBothASecondAndAnHour() {
        MutableClock clock = new MutableClock(NOW);
        Fixture fixture = fixture(clock);
        ShortLink oneSecond = service(fixture, Duration.ofSeconds(1)).create(URL, null).link();
        ShortLink oneHour = service(fixture, Duration.ofHours(1)).create(URL, null).link();

        assertEquals(NOW.plusSeconds(1), oneSecond.expiresAt());
        assertEquals(NOW.plus(Duration.ofHours(1)), oneHour.expiresAt());

        clock.advance(Duration.ofMillis(999));
        assertTrue(fixture.expiration.removeExpired().isEmpty());

        clock.advance(Duration.ofMillis(1));
        List<ShortLink> removed = fixture.expiration.removeExpired();
        assertEquals(List.of(oneSecond.code()), removed.stream().map(ShortLink::code).toList());
        assertTrue(fixture.links.findByCode(oneSecond.code()).isEmpty());
        assertTrue(fixture.links.findByCode(oneHour.code()).isPresent());

        clock.advance(Duration.ofHours(1).minusSeconds(1));
        List<ShortLink> removedLater = fixture.expiration.removeExpired();
        assertEquals(List.of(oneHour.code()), removedLater.stream().map(ShortLink::code).toList());
        assertTrue(fixture.links.findByCode(oneHour.code()).isEmpty());

        List<Notification> notices = fixture.notifications.findByUserId(oneSecond.ownerId());
        assertEquals(2, notices.size());
        assertTrue(notices.stream().allMatch(notice -> notice.type() == NotificationType.EXPIRED));
        assertTrue(notices.stream().allMatch(notice -> notice.message().contains("Создайте новую ссылку")));
    }

    @Test
    void repeatedCleanupDoesNotDuplicateTheNotification() {
        MutableClock clock = new MutableClock(NOW);
        Fixture fixture = fixture(clock);
        ShortLink link = service(fixture, Duration.ofSeconds(1)).create(URL, null).link();
        clock.advance(Duration.ofSeconds(1));

        fixture.expiration.removeExpired();
        fixture.expiration.removeExpired();

        assertEquals(1, fixture.notifications.findByUserId(link.ownerId()).size());
    }

    @Test
    void openingAnExpiredLinkDeletesItAndDoesNotOpenTheBrowser() {
        MutableClock clock = new MutableClock(NOW);
        Fixture fixture = fixture(clock);
        RecordingRedirector redirector = new RecordingRedirector();
        ShortLinkService service = service(fixture, Duration.ofSeconds(1), redirector);
        CreatedLink created = service.create(URL, 5);
        clock.advance(Duration.ofSeconds(1));

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.open(created.link().code()));

        assertTrue(error.getMessage().contains("Срок ссылки истёк"));
        assertTrue(redirector.opened.isEmpty());
        assertTrue(fixture.links.findByCode(created.link().code()).isEmpty());
        assertEquals(NotificationType.EXPIRED, fixture.notifications.findByUserId(created.owner().id()).get(0).type());
        assertThrows(IllegalArgumentException.class, () -> service.open(created.link().code()));
    }

    @Test
    void schedulerRemovesLinksThatReachedTheDeadline() throws Exception {
        MutableClock clock = new MutableClock(NOW);
        Fixture fixture = fixture(clock);
        ShortLink link = service(fixture, Duration.ofSeconds(1)).create(URL, null).link();
        clock.advance(Duration.ofSeconds(1));

        try (ExpirationScheduler scheduler = new ExpirationScheduler(fixture.expiration, Duration.ofMillis(20))) {
            long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
            while (System.nanoTime() < deadline) {
                try {
                    if (fixture.links.findByCode(link.code()).isEmpty()) {
                        break;
                    }
                } catch (RuntimeException exception) {
                    // Планировщик в этот момент переписывает файл.
                }
                Thread.sleep(10);
            }
        }

        assertTrue(fixture.links.findByCode(link.code()).isEmpty());
        assertEquals(1, fixture.notifications.findByUserId(link.ownerId()).size());
    }

    private Fixture fixture(Clock clock) {
        JsonDatabase database = new JsonDatabase(tempDir.resolve("store.json"));
        ShortLinkRepository links = new JsonShortLinkRepository(database);
        NotificationRepository notifications = new JsonNotificationRepository(database);
        UserRepository users = new JsonUserRepository(database);
        ExpirationService expiration = new ExpirationService(links, notifications, clock, "clck.ru/");
        return new Fixture(users, links, notifications, expiration, clock);
    }

    private ShortLinkService service(Fixture fixture, Duration ttl) {
        return service(fixture, ttl, uri -> {
        });
    }

    private ShortLinkService service(Fixture fixture, Duration ttl, UrlRedirector redirector) {
        return new ShortLinkService(
                new UserService(fixture.users, tempDir.resolve("user.id"), fixture.clock),
                fixture.links,
                fixture.notifications,
                fixture.expiration,
                new ShortCodeGenerator(fixture.links),
                redirector,
                ttl,
                "clck.ru/",
                fixture.clock
        );
    }

    private record Fixture(
            UserRepository users,
            ShortLinkRepository links,
            NotificationRepository notifications,
            ExpirationService expiration,
            Clock clock
    ) {
    }

    private static final class MutableClock extends Clock {
        private volatile Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private static final class RecordingRedirector implements UrlRedirector {
        private final List<URI> opened = new ArrayList<>();

        @Override
        public void open(URI uri) {
            opened.add(uri);
        }
    }
}
