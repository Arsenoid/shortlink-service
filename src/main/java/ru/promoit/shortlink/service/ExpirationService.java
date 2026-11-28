package ru.promoit.shortlink.service;

import ru.promoit.shortlink.model.Notification;
import ru.promoit.shortlink.model.NotificationType;
import ru.promoit.shortlink.model.ShortLink;
import ru.promoit.shortlink.repository.NotificationRepository;
import ru.promoit.shortlink.repository.ShortLinkRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class ExpirationService {

    private final ShortLinkRepository links;
    private final NotificationRepository notifications;
    private final Clock clock;
    private final String prefix;

    public ExpirationService(
            ShortLinkRepository links,
            NotificationRepository notifications,
            Clock clock,
            String prefix
    ) {
        this.links = Objects.requireNonNull(links, "links");
        this.notifications = Objects.requireNonNull(notifications, "notifications");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.prefix = Objects.requireNonNull(prefix, "prefix");
    }

    public synchronized List<ShortLink> removeExpired() {
        Instant now = clock.instant();
        List<ShortLink> expired = new ArrayList<>();
        for (ShortLink link : links.findAll()) {
            if (!link.expired(now)) {
                continue;
            }
            links.deleteByCode(link.code());
            notifications.save(new Notification(
                    UUID.randomUUID(),
                    link.ownerId(),
                    NotificationType.EXPIRED,
                    link.code(),
                    "Срок ссылки " + prefix + link.code() + " истёк. Создайте новую ссылку.",
                    now,
                    false
            ));
            expired.add(link);
        }
        return List.copyOf(expired);
    }
}
