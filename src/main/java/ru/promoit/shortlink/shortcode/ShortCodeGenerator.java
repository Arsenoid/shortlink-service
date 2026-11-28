package ru.promoit.shortlink.shortcode;

import ru.promoit.shortlink.repository.ShortLinkRepository;

import java.security.SecureRandom;
import java.util.Objects;
import java.util.Random;
import java.util.function.Predicate;

public final class ShortCodeGenerator {

    public static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    public static final int LENGTH = 6;
    private static final int MAX_ATTEMPTS = 32;

    private final Predicate<String> codeTaken;
    private final Random random;

    public ShortCodeGenerator(ShortLinkRepository links) {
        this(code -> links.findByCode(code).isPresent(), new SecureRandom());
    }

    public ShortCodeGenerator(Predicate<String> codeTaken, Random random) {
        this.codeTaken = Objects.requireNonNull(codeTaken, "codeTaken");
        this.random = Objects.requireNonNull(random, "random");
    }

    public String nextCode() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String code = randomCode();
            if (!codeTaken.test(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Не удалось подобрать свободный короткий код");
    }

    private String randomCode() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int index = 0; index < LENGTH; index++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
