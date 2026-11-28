package ru.promoit.shortlink.service;

import ru.promoit.shortlink.model.User;
import ru.promoit.shortlink.repository.UserRepository;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class UserService {

    private final UserRepository users;
    private final Path userIdFile;
    private final Clock clock;

    public UserService(UserRepository users, Path userIdFile, Clock clock) {
        this.users = Objects.requireNonNull(users, "users");
        this.userIdFile = userIdFile.toAbsolutePath().normalize();
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public UserAccount current() {
        synchronized (this) {
            Optional<UUID> storedId = readId();
            if (storedId.isPresent()) {
                return existing(storedId.get());
            }
            UUID id = UUID.randomUUID();
            writeId(id);
            User user = new User(id, clock.instant());
            users.save(user);
            return new UserAccount(user, true);
        }
    }

    public Optional<User> findCurrent() {
        synchronized (this) {
            return readId().flatMap(users::findById);
        }
    }

    private UserAccount existing(UUID id) {
        return users.findById(id)
                .map(user -> new UserAccount(user, false))
                .orElseGet(() -> {
                    User restored = new User(id, clock.instant());
                    users.save(restored);
                    return new UserAccount(restored, false);
                });
    }

    private Optional<UUID> readId() {
        try {
            if (Files.notExists(userIdFile)) {
                return Optional.empty();
            }
            String raw = Files.readString(userIdFile, StandardCharsets.UTF_8).trim();
            if (raw.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(UUID.fromString(raw));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        } catch (IOException exception) {
            throw new UncheckedIOException("Не удалось прочитать " + userIdFile, exception);
        }
    }

    private void writeId(UUID id) {
        try {
            Path parent = userIdFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(userIdFile, id.toString(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("Не удалось записать " + userIdFile, exception);
        }
    }
}
