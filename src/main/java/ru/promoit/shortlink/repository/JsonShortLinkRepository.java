package ru.promoit.shortlink.repository;

import ru.promoit.shortlink.model.ShortLink;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class JsonShortLinkRepository implements ShortLinkRepository {

    private final JsonDatabase database;

    public JsonShortLinkRepository(JsonDatabase database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public void save(ShortLink link) {
        Objects.requireNonNull(link, "link");
        database.update(data -> {
            data.getLinks().removeIf(existing -> existing.code().equals(link.code()));
            data.getLinks().add(link);
        });
    }

    @Override
    public Optional<ShortLink> findByCode(String code) {
        Objects.requireNonNull(code, "code");
        return database.read().getLinks().stream()
                .filter(link -> link.code().equals(code))
                .findFirst();
    }

    @Override
    public List<ShortLink> findByOwnerId(UUID ownerId) {
        Objects.requireNonNull(ownerId, "ownerId");
        return database.read().getLinks().stream()
                .filter(link -> link.ownerId().equals(ownerId))
                .toList();
    }

    @Override
    public List<ShortLink> findAll() {
        return List.copyOf(database.read().getLinks());
    }

    @Override
    public void deleteByCode(String code) {
        Objects.requireNonNull(code, "code");
        database.update(data -> data.getLinks().removeIf(link -> link.code().equals(code)));
    }
}
