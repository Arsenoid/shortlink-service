package ru.promoit.shortlink;

import ru.promoit.shortlink.config.AppConfig;
import ru.promoit.shortlink.console.ConsoleApp;
import ru.promoit.shortlink.redirect.BrowserRedirector;
import ru.promoit.shortlink.repository.JsonDatabase;
import ru.promoit.shortlink.repository.JsonNotificationRepository;
import ru.promoit.shortlink.repository.JsonShortLinkRepository;
import ru.promoit.shortlink.repository.JsonUserRepository;
import ru.promoit.shortlink.repository.NotificationRepository;
import ru.promoit.shortlink.repository.ShortLinkRepository;
import ru.promoit.shortlink.repository.UserRepository;
import ru.promoit.shortlink.service.ExpirationScheduler;
import ru.promoit.shortlink.service.ExpirationService;
import ru.promoit.shortlink.service.ShortLinkService;
import ru.promoit.shortlink.service.UserService;
import ru.promoit.shortlink.shortcode.ShortCodeGenerator;

import java.time.Clock;

public final class Main {

    public static void main(String[] args) {
        AppConfig config = AppConfig.load();
        Clock clock = Clock.systemUTC();
        JsonDatabase database = new JsonDatabase(config.dataFile());
        ShortLinkRepository links = new JsonShortLinkRepository(database);
        NotificationRepository notifications = new JsonNotificationRepository(database);
        UserRepository users = new JsonUserRepository(database);
        ExpirationService expiration = new ExpirationService(
                links,
                notifications,
                clock,
                config.shortLinkPrefix()
        );
        ShortLinkService service = new ShortLinkService(
                new UserService(users, config.userIdFile(), clock),
                links,
                notifications,
                expiration,
                new ShortCodeGenerator(links),
                new BrowserRedirector(),
                config.linkTtl(),
                config.shortLinkPrefix(),
                clock
        );
        try (ExpirationScheduler scheduler = new ExpirationScheduler(expiration, config.cleanupInterval())) {
            new ConsoleApp(service, config.linkTtlRaw(), System.in, System.out).run();
        }
    }
}
