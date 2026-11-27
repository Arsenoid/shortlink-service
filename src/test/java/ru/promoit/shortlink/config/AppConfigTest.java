package ru.promoit.shortlink.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AppConfigTest {

    @Test
    void readsPackagedDefaults() {
        AppConfig config = AppConfig.load();

        assertEquals("clck.ru/", config.shortLinkPrefix());
        assertEquals(Duration.ofHours(24), config.linkTtl());
        assertEquals("24h", config.linkTtlRaw());
        assertEquals(Duration.ofSeconds(5), config.cleanupInterval());
        assertEquals("data/store.json", config.dataFile().toString());
        assertEquals("data/user.id", config.userIdFile().toString());
    }

    @Test
    void parsesHourMinuteAndSecondIntervals() {
        assertEquals(Duration.ofHours(1), configWith("shortlink.ttl", "1h").linkTtl());
        assertEquals(Duration.ofMinutes(30), configWith("shortlink.ttl", "30m").linkTtl());
        assertEquals(Duration.ofSeconds(10), configWith("shortlink.ttl", "10s").linkTtl());
        assertEquals(Duration.ofHours(24), configWith("shortlink.ttl", "PT24H").linkTtl());
    }

    @Test
    void addsSlashToPrefix() {
        assertEquals("clck.ru/", configWith("shortlink.prefix", "clck.ru").shortLinkPrefix());
    }

    @Test
    void rejectsUnknownDuration() {
        Properties properties = new Properties();
        properties.setProperty("shortlink.ttl", "soon");

        assertThrows(IllegalArgumentException.class, () -> AppConfig.from(properties));
    }

    private static AppConfig configWith(String key, String value) {
        Properties properties = new Properties();
        properties.setProperty(key, value);
        return AppConfig.from(properties);
    }
}
