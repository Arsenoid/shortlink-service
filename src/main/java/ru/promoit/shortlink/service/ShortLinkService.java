package ru.promoit.shortlink.service;

import ru.promoit.shortlink.model.Notification;
import ru.promoit.shortlink.model.NotificationType;
import ru.promoit.shortlink.model.ShortLink;
import ru.promoit.shortlink.model.User;
import ru.promoit.shortlink.redirect.UrlRedirector;
import ru.promoit.shortlink.repository.NotificationRepository;
import ru.promoit.shortlink.repository.ShortLinkRepository;
import ru.promoit.shortlink.shortcode.ShortCodeGenerator;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class ShortLinkService {

    private final UserService users;
    private final ShortLinkRepository links;
    private final NotificationRepository notifications;
    private final ExpirationService expiration;
    private final ShortCodeGenerator codes;
    private final UrlRedirector redirector;
    private final Duration ttl;
    private final String prefix;
    private final Clock clock;

    public ShortLinkService(
            UserService users,
            ShortLinkRepository links,
            NotificationRepository notifications,
            ExpirationService expiration,
            ShortCodeGenerator codes,
            UrlRedirector redirector,
            Duration ttl,
            String prefix,
            Clock clock
    ) {
        this.users = Objects.requireNonNull(users, "users");
        this.links = Objects.requireNonNull(links, "links");
        this.notifications = Objects.requireNonNull(notifications, "notifications");
        this.expiration = Objects.requireNonNull(expiration, "expiration");
        this.codes = Objects.requireNonNull(codes, "codes");
        this.redirector = Objects.requireNonNull(redirector, "redirector");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.prefix = Objects.requireNonNull(prefix, "prefix");
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("Срок жизни ссылки должен быть больше нуля");
        }
        this.ttl = ttl;
    }

    public CreatedLink create(String originalUrl, Integer clickLimit) {
        expiration.removeExpired();
        String url = normalizeUrl(originalUrl);
        requireClickLimit(clickLimit);
        UserAccount account = users.current();
        Instant now = clock.instant();
        ShortLink link = new ShortLink(
                codes.nextCode(),
                url,
                account.user().id(),
                clickLimit,
                0,
                now,
                now.plus(ttl)
        );
        links.save(link);
        return new CreatedLink(link, account.user(), account.newUser());
    }

    public ShortLink open(String codeOrShortUrl) {
        String code = extractCode(codeOrShortUrl);
        if (expired(code)) {
            throw new IllegalStateException("Срок ссылки истёк. Создайте новую ссылку.");
        }
        ShortLink link = links.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Ссылка не найдена"));
        if (link.limitReached()) {
            throw new IllegalStateException("Лимит переходов исчерпан. Создайте новую ссылку.");
        }
        ShortLink updated = link.withClickCount(link.clickCount() + 1);
        links.save(updated);
        if (updated.limitReached()) {
            notifications.save(new Notification(
                    UUID.randomUUID(),
                    updated.ownerId(),
                    NotificationType.LIMIT_REACHED,
                    updated.code(),
                    "Лимит переходов по ссылке " + shortUrl(updated) + " исчерпан. Создайте новую ссылку.",
                    clock.instant(),
                    false
            ));
        }
        redirector.open(URI.create(updated.originalUrl()));
        return updated;
    }

    public ShortLink changeClickLimit(String codeOrShortUrl, Integer clickLimit) {
        requireClickLimit(clickLimit);
        String code = extractCode(codeOrShortUrl);
        if (expired(code)) {
            throw new IllegalStateException("Срок ссылки истёк. Создайте новую ссылку.");
        }
        UserAccount actor = users.current();
        ShortLink link = links.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Ссылка не найдена"));
        if (!link.ownerId().equals(actor.user().id())) {
            throw new AccessDeniedException("Изменять лимит может только владелец ссылки");
        }
        ShortLink updated = link.withClickLimit(clickLimit);
        links.save(updated);
        return updated;
    }

    public void delete(String codeOrShortUrl) {
        String code = extractCode(codeOrShortUrl);
        if (expired(code)) {
            throw new IllegalStateException("Срок ссылки истёк. Создайте новую ссылку.");
        }
        UserAccount actor = users.current();
        ShortLink link = links.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Ссылка не найдена"));
        if (!link.ownerId().equals(actor.user().id())) {
            throw new AccessDeniedException("Удалять ссылку может только её владелец");
        }
        links.deleteByCode(code);
    }

    public List<ShortLink> listMine() {
        expiration.removeExpired();
        return users.findCurrent()
                .map(user -> links.findByOwnerId(user.id()))
                .orElse(List.of());
    }

    public List<Notification> readNewNotifications() {
        expiration.removeExpired();
        Optional<User> user = users.findCurrent();
        if (user.isEmpty()) {
            return List.of();
        }
        List<Notification> unread = notifications.findByUserId(user.get().id()).stream()
                .filter(notification -> !notification.read())
                .toList();
        unread.forEach(notification -> notifications.save(notification.markRead()));
        return unread;
    }

    public String shortUrl(ShortLink link) {
        Objects.requireNonNull(link, "link");
        return prefix + link.code();
    }

    private boolean expired(String code) {
        return expiration.removeExpired().stream().anyMatch(link -> link.code().equals(code));
    }

    private String extractCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Укажите короткую ссылку");
        }
        String value = stripDecorations(raw.trim());
        if (value.startsWith(prefix)) {
            value = value.substring(prefix.length());
        } else {
            int scheme = value.indexOf("://");
            if (scheme >= 0) {
                value = value.substring(scheme + 3);
            }
            int slash = value.lastIndexOf('/');
            if (slash >= 0) {
                value = value.substring(slash + 1);
            }
        }
        value = stripDecorations(value);
        if (value.length() != ShortCodeGenerator.LENGTH
                || value.chars().anyMatch(symbol -> ShortCodeGenerator.ALPHABET.indexOf(symbol) < 0)) {
            throw new IllegalArgumentException("Некорректный короткий код");
        }
        return value;
    }

    private static String stripDecorations(String value) {
        int cut = value.length();
        int query = value.indexOf('?');
        int fragment = value.indexOf('#');
        if (query >= 0) {
            cut = Math.min(cut, query);
        }
        if (fragment >= 0) {
            cut = Math.min(cut, fragment);
        }
        String stripped = value.substring(0, cut);
        while (stripped.endsWith("/")) {
            stripped = stripped.substring(0, stripped.length() - 1);
        }
        return stripped;
    }

    private static void requireClickLimit(Integer clickLimit) {
        if (clickLimit != null && clickLimit < 1) {
            throw new IllegalArgumentException("Лимит переходов должен быть больше нуля");
        }
    }

    private static String normalizeUrl(String originalUrl) {
        if (originalUrl == null || originalUrl.isBlank()) {
            throw new IllegalArgumentException("Укажите адрес ссылки");
        }
        String url = originalUrl.trim();
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Некорректный адрес ссылки");
        }
        String scheme = uri.getScheme();
        if (scheme == null
                || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                || uri.getHost() == null) {
            throw new IllegalArgumentException("Некорректный адрес ссылки");
        }
        return url;
    }
}
