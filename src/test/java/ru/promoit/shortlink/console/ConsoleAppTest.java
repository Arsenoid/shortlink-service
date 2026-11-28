package ru.promoit.shortlink.console;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.promoit.shortlink.redirect.UrlRedirector;
import ru.promoit.shortlink.repository.JsonDatabase;
import ru.promoit.shortlink.repository.JsonNotificationRepository;
import ru.promoit.shortlink.repository.JsonShortLinkRepository;
import ru.promoit.shortlink.repository.JsonUserRepository;
import ru.promoit.shortlink.repository.NotificationRepository;
import ru.promoit.shortlink.repository.ShortLinkRepository;
import ru.promoit.shortlink.repository.UserRepository;
import ru.promoit.shortlink.service.ExpirationService;
import ru.promoit.shortlink.service.ShortLinkService;
import ru.promoit.shortlink.service.UserService;
import ru.promoit.shortlink.shortcode.ShortCodeGenerator;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleAppTest {

    private static final String URL = "https://example.com/page";
    private static final Instant NOW = Instant.parse("2026-11-28T09:00:00Z");

    @TempDir
    Path tempDir;

    @Test
    void menuCreatesOpensNotifiesAndDeletes() {
        RecordingRedirector redirector = new RecordingRedirector();
        Fixture fixture = fixture(new MutableClock(NOW), Duration.ofHours(24));
        ShortLinkService service = service(fixture, tempDir.resolve("user.id"), redirector);
        String output = run(service, String.join("\n",
                "1",
                URL,
                "1",
                "2",
                "3",
                "000000",
                "6",
                "6",
                "3",
                "000000",
                "5",
                "000000",
                "0"
        ));

        assertTrue(output.contains("Короткая ссылка: clck.ru/000000"));
        assertTrue(output.contains("Ваш идентификатор:"));
        assertTrue(output.contains("Адрес: " + URL));
        assertTrue(output.contains("Переходы: 0 из 1"));
        assertTrue(output.contains("Открыт адрес: " + URL));
        assertEquals(List.of(URI.create(URL)), redirector.opened);
        assertTrue(output.contains("Лимит. Лимит переходов по ссылке clck.ru/000000 исчерпан"));
        assertTrue(output.contains("Новых уведомлений нет."));
        assertTrue(output.contains("Лимит переходов исчерпан"));
        assertTrue(output.contains("Ссылка удалена."));
        assertTrue(fixture.links.findByCode("000000").isEmpty());
    }

    @Test
    void strangerCannotChangeOrDelete() {
        Fixture fixture = fixture(new MutableClock(NOW), Duration.ofHours(24));
        service(fixture, tempDir.resolve("owner.id"), uri -> {
        }).create(URL, 5);

        String output = run(
                service(fixture, tempDir.resolve("stranger.id"), uri -> {
                }),
                String.join("\n", "4", "000000", "2", "5", "000000", "0")
        );

        assertTrue(output.contains("Изменять лимит может только владелец ссылки"));
        assertTrue(output.contains("Удалять ссылку может только её владелец"));
        assertEquals(5, fixture.links.findByCode("000000").orElseThrow().clickLimit());
        assertTrue(fixture.links.findByCode("000000").isPresent());
    }

    @Test
    void showsExpirationNotice() {
        MutableClock clock = new MutableClock(NOW);
        Fixture fixture = fixture(clock, Duration.ofSeconds(1));
        ShortLinkService service = service(fixture, tempDir.resolve("user.id"), uri -> {
        });
        service.create(URL, null);
        clock.advance(Duration.ofSeconds(1));

        String output = run(service, String.join("\n", "6", "0"));

        assertTrue(output.contains("Срок. Срок ссылки clck.ru/000000 истёк"));
        assertTrue(fixture.links.findByCode("000000").isEmpty());
    }

    @Test
    void rejectsEmptyAddressAndUnknownCommand() {
        Fixture fixture = fixture(new MutableClock(NOW), Duration.ofHours(24));
        String output = run(
                service(fixture, tempDir.resolve("user.id"), uri -> {
                }),
                String.join("\n", "1", " ", "1", "9", "0")
        );

        assertTrue(output.contains("Укажите адрес ссылки"));
        assertTrue(output.contains("Неизвестная команда."));
        assertTrue(output.contains("До свидания."));
    }

    private String run(ShortLinkService service, String script) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        ConsoleApp app = new ConsoleApp(
                service,
                "24h",
                new ByteArrayInputStream(script.getBytes(StandardCharsets.UTF_8)),
                new PrintStream(buffer, true, StandardCharsets.UTF_8)
        );
        app.run();
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private Fixture fixture(Clock clock, Duration ttl) {
        JsonDatabase database = new JsonDatabase(tempDir.resolve("store.json"));
        ShortLinkRepository links = new JsonShortLinkRepository(database);
        NotificationRepository notifications = new JsonNotificationRepository(database);
        UserRepository users = new JsonUserRepository(database);
        ExpirationService expiration = new ExpirationService(links, notifications, clock, "clck.ru/");
        return new Fixture(users, links, notifications, expiration, clock, ttl);
    }

    private ShortLinkService service(Fixture fixture, Path userIdFile, UrlRedirector redirector) {
        return new ShortLinkService(
                new UserService(fixture.users, userIdFile, fixture.clock),
                fixture.links,
                fixture.notifications,
                fixture.expiration,
                new ShortCodeGenerator(code -> fixture.links.findByCode(code).isPresent(), zeros()),
                redirector,
                fixture.ttl,
                "clck.ru/",
                fixture.clock
        );
    }

    private static Random zeros() {
        return new Random() {
            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
    }

    private record Fixture(
            UserRepository users,
            ShortLinkRepository links,
            NotificationRepository notifications,
            ExpirationService expiration,
            Clock clock,
            Duration ttl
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
