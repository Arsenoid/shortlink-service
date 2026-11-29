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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpecificationTest {

    private static final String URL = "https://www.baeldung.com/java-9-http-client";
    private static final Instant NOW = Instant.parse("2026-11-28T09:00:00Z");

    @TempDir
    Path tempDir;

    @Test
    void twoUsersShorteningTheSameUrlReceiveDifferentCodes() {
        Fixture fixture = fixture(Clock.fixed(NOW, ZoneOffset.UTC));
        ShortLink first = service(fixture, "first.id", Duration.ofHours(24)).create(URL, null).link();
        ShortLink second = service(fixture, "second.id", Duration.ofHours(24)).create(URL, null).link();

        assertEquals(URL, first.originalUrl());
        assertEquals(URL, second.originalUrl());
        assertNotEquals(first.ownerId(), second.ownerId());
        assertNotEquals(first.code(), second.code());
    }

    @Test
    void transitionBeyondTheLimitIsBlockedAndNotifiesTheOwner() {
        RecordingRedirector redirector = new RecordingRedirector();
        Fixture fixture = fixture(Clock.fixed(NOW, ZoneOffset.UTC));
        ShortLinkService service = service(fixture, "user.id", Duration.ofHours(24), redirector);
        CreatedLink created = service.create(URL, 1);

        service.open(created.link().code());
        IllegalStateException blocked = assertThrows(
                IllegalStateException.class,
                () -> service.open(created.link().code())
        );

        assertTrue(blocked.getMessage().contains("Лимит переходов исчерпан"));
        assertEquals(List.of(URI.create(URL)), redirector.opened);
        assertEquals(1, fixture.links.findByCode(created.link().code()).orElseThrow().clickCount());
        List<Notification> notices = fixture.notifications.findByUserId(created.owner().id());
        assertEquals(1, notices.size());
        assertEquals(NotificationType.LIMIT_REACHED, notices.get(0).type());
        assertTrue(notices.get(0).message().contains("Создайте новую ссылку"));
    }

    @Test
    void expiredLinkIsDeletedAndNotifiesTheOwner() {
        MutableClock clock = new MutableClock(NOW);
        Fixture fixture = fixture(clock);
        ShortLinkService service = service(fixture, "user.id", Duration.ofSeconds(1));
        CreatedLink created = service.create(URL, null);
        clock.advance(Duration.ofSeconds(1));

        IllegalStateException blocked = assertThrows(
                IllegalStateException.class,
                () -> service.open(created.link().code())
        );

        assertTrue(blocked.getMessage().contains("Срок ссылки истёк"));
        assertTrue(fixture.links.findByCode(created.link().code()).isEmpty());
        List<Notification> notices = fixture.notifications.findByUserId(created.owner().id());
        assertEquals(1, notices.size());
        assertEquals(NotificationType.EXPIRED, notices.get(0).type());
        assertTrue(notices.get(0).message().contains("Создайте новую ссылку"));
    }

    @Test
    void secondAndHourLifetimesFollowTheSameRule() {
        MutableClock clock = new MutableClock(NOW);
        Fixture fixture = fixture(clock);
        ShortLink shortLived = service(fixture, "user.id", Duration.ofSeconds(1)).create(URL, null).link();
        ShortLink longLived = service(fixture, "user.id", Duration.ofHours(1)).create(URL, null).link();

        clock.advance(Duration.ofMillis(999));
        assertTrue(fixture.expiration.removeExpired().isEmpty());

        clock.advance(Duration.ofMillis(1));
        assertEquals(List.of(shortLived.code()), codes(fixture.expiration.removeExpired()));
        assertTrue(fixture.links.findByCode(longLived.code()).isPresent());

        clock.advance(Duration.ofHours(1).minusSeconds(1));
        assertEquals(List.of(longLived.code()), codes(fixture.expiration.removeExpired()));
        assertEquals(2, fixture.notifications.findByUserId(shortLived.ownerId()).size());
    }

    @Test
    void foreignUserCannotChangeOrDeleteLink() {
        Fixture fixture = fixture(Clock.fixed(NOW, ZoneOffset.UTC));
        ShortLinkService owner = service(fixture, "owner.id", Duration.ofHours(24));
        CreatedLink created = owner.create(URL, 5);
        ShortLinkService stranger = service(fixture, "stranger.id", Duration.ofHours(24));

        assertThrows(AccessDeniedException.class, () -> stranger.changeClickLimit(created.link().code(), 1));
        assertThrows(AccessDeniedException.class, () -> stranger.delete(created.link().code()));

        ShortLink stored = fixture.links.findByCode(created.link().code()).orElseThrow();
        assertEquals(created.owner().id(), stored.ownerId());
        assertEquals(5, stored.clickLimit());
    }

    private static List<String> codes(List<ShortLink> links) {
        return links.stream().map(ShortLink::code).toList();
    }

    private Fixture fixture(Clock clock) {
        JsonDatabase database = new JsonDatabase(tempDir.resolve("store.json"));
        ShortLinkRepository links = new JsonShortLinkRepository(database);
        NotificationRepository notifications = new JsonNotificationRepository(database);
        UserRepository users = new JsonUserRepository(database);
        ExpirationService expiration = new ExpirationService(links, notifications, clock, "clck.ru/");
        return new Fixture(users, links, notifications, expiration, clock);
    }

    private ShortLinkService service(Fixture fixture, String userFile, Duration ttl) {
        return service(fixture, userFile, ttl, uri -> {
        });
    }

    private ShortLinkService service(Fixture fixture, String userFile, Duration ttl, UrlRedirector redirector) {
        return new ShortLinkService(
                new UserService(fixture.users, tempDir.resolve(userFile), fixture.clock),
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
        private Instant instant;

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
