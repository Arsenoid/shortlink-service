package ru.promoit.shortlink.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record AppConfig(
        String shortLinkPrefix,
        Duration linkTtl,
        String linkTtlRaw,
        Duration cleanupInterval,
        String cleanupIntervalRaw,
        Path dataFile,
        Path userIdFile
) {

    private static final String DEFAULT_PREFIX = "clck.ru/";
    private static final String DEFAULT_TTL = "24h";
    private static final String DEFAULT_CLEANUP = "5s";
    private static final String DEFAULT_DATA_FILE = "data/store.json";
    private static final String DEFAULT_USER_ID_FILE = "data/user.id";
    private static final Pattern DURATION = Pattern.compile("(\\d+)\\s*(ms|s|m|h|d)");

    public static AppConfig load() {
        Properties properties = new Properties();
        loadClasspath(properties);
        loadLocalFile(properties);
        return from(properties);
    }

    public static AppConfig from(Properties properties) {
        String prefix = properties.getProperty("shortlink.prefix", DEFAULT_PREFIX).trim();
        if (prefix.isEmpty()) {
            prefix = DEFAULT_PREFIX;
        }
        if (!prefix.endsWith("/")) {
            prefix = prefix + "/";
        }

        String ttlRaw = properties.getProperty("shortlink.ttl", DEFAULT_TTL).trim();
        String cleanupRaw = properties.getProperty("shortlink.cleanup-interval", DEFAULT_CLEANUP).trim();
        String dataFile = properties.getProperty("shortlink.data-file", DEFAULT_DATA_FILE).trim();
        String userIdFile = properties.getProperty("shortlink.user-id-file", DEFAULT_USER_ID_FILE).trim();

        return new AppConfig(
                prefix,
                parseDuration(ttlRaw),
                ttlRaw,
                parseDuration(cleanupRaw),
                cleanupRaw,
                Path.of(dataFile),
                Path.of(userIdFile)
        );
    }

    private static void loadClasspath(Properties properties) {
        try (InputStream input = AppConfig.class.getResourceAsStream("/application.properties")) {
            if (input == null) {
                return;
            }
            try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Не удалось прочитать application.properties", exception);
        }
    }

    private static void loadLocalFile(Properties properties) {
        Path local = Path.of("application.properties");
        if (Files.notExists(local)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(local, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException exception) {
            throw new UncheckedIOException("Не удалось прочитать " + local.toAbsolutePath(), exception);
        }
    }

    static Duration parseDuration(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Пустой срок. Примеры: 24h, 1h, 30m, 10s");
        }
        String upper = value.toUpperCase(Locale.ROOT);
        if (upper.startsWith("P")) {
            return Duration.parse(upper);
        }
        Matcher matcher = DURATION.matcher(value.toLowerCase(Locale.ROOT));
        if (!matcher.matches()) {
            throw new IllegalArgumentException(
                    "Не понял срок \"" + raw + "\". Примеры: 24h, 1h, 30m, 10s"
            );
        }
        long amount = Long.parseLong(matcher.group(1));
        return switch (matcher.group(2)) {
            case "ms" -> Duration.ofMillis(amount);
            case "s" -> Duration.ofSeconds(amount);
            case "m" -> Duration.ofMinutes(amount);
            case "h" -> Duration.ofHours(amount);
            case "d" -> Duration.ofDays(amount);
            default -> throw new IllegalArgumentException("Не понял срок \"" + raw + "\"");
        };
    }
}
