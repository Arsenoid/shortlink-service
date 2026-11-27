package ru.promoit.shortlink.repository;

import ru.promoit.shortlink.model.User;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class JsonUserRepository implements UserRepository {

    private final JsonDatabase database;

    public JsonUserRepository(JsonDatabase database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public void save(User user) {
        Objects.requireNonNull(user, "user");
        database.update(data -> {
            data.getUsers().removeIf(existing -> existing.id().equals(user.id()));
            data.getUsers().add(user);
        });
    }

    @Override
    public Optional<User> findById(UUID id) {
        Objects.requireNonNull(id, "id");
        return database.read().getUsers().stream()
                .filter(user -> user.id().equals(id))
                .findFirst();
    }
}
