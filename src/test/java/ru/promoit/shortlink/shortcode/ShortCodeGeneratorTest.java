package ru.promoit.shortlink.shortcode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.promoit.shortlink.model.ShortLink;
import ru.promoit.shortlink.repository.JsonDatabase;
import ru.promoit.shortlink.repository.JsonShortLinkRepository;
import ru.promoit.shortlink.repository.ShortLinkRepository;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShortCodeGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void skipsCodeThatIsAlreadyStored() {
        ShortLinkRepository links = new JsonShortLinkRepository(new JsonDatabase(tempDir.resolve("store.json")));
        Instant now = Instant.parse("2026-11-28T09:00:00Z");
        links.save(new ShortLink(
                "000000",
                "https://example.com",
                UUID.randomUUID(),
                null,
                0,
                now,
                now.plusSeconds(60)
        ));

        ShortCodeGenerator generator = new ShortCodeGenerator(
                code -> links.findByCode(code).isPresent(),
                sequence(0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0)
        );

        assertEquals("100000", generator.nextCode());
    }

    @Test
    void codeContainsSixBase62Characters() {
        ShortCodeGenerator generator = new ShortCodeGenerator(code -> false, new Random(1));

        String code = generator.nextCode();

        assertEquals(ShortCodeGenerator.LENGTH, code.length());
        assertTrue(code.chars().allMatch(symbol -> ShortCodeGenerator.ALPHABET.indexOf(symbol) >= 0));
    }

    @Test
    void failsWhenEveryCodeIsTaken() {
        ShortCodeGenerator generator = new ShortCodeGenerator(code -> true, new Random() {
            @Override
            public int nextInt(int bound) {
                return 0;
            }
        });

        assertThrows(IllegalStateException.class, generator::nextCode);
    }

    private static Random sequence(int... values) {
        AtomicInteger cursor = new AtomicInteger();
        return new Random() {
            @Override
            public int nextInt(int bound) {
                return values[cursor.getAndIncrement()];
            }
        };
    }
}
