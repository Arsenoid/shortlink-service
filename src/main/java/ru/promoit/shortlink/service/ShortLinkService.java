package ru.promoit.shortlink.service;

import ru.promoit.shortlink.model.ShortLink;
import ru.promoit.shortlink.repository.ShortLinkRepository;
import ru.promoit.shortlink.shortcode.ShortCodeGenerator;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public final class ShortLinkService {

    private final UserService users;
    private final ShortLinkRepository links;
    private final ShortCodeGenerator codes;
    private final Duration ttl;
    private final String prefix;
    private final Clock clock;

    public ShortLinkService(
            UserService users,
            ShortLinkRepository links,
            ShortCodeGenerator codes,
            Duration ttl,
            String prefix,
            Clock clock
    ) {
        this.users = Objects.requireNonNull(users, "users");
        this.links = Objects.requireNonNull(links, "links");
        this.codes = Objects.requireNonNull(codes, "codes");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.prefix = Objects.requireNonNull(prefix, "prefix");
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("Срок жизни ссылки должен быть больше нуля");
        }
        this.ttl = ttl;
    }

    public CreatedLink create(String originalUrl, Integer clickLimit) {
        String url = normalizeUrl(originalUrl);
        if (clickLimit != null && clickLimit < 1) {
            throw new IllegalArgumentException("Лимит переходов должен быть больше нуля");
        }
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

    public String shortUrl(ShortLink link) {
        Objects.requireNonNull(link, "link");
        return prefix + link.code();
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
