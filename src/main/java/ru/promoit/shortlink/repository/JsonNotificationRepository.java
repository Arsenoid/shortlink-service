package ru.promoit.shortlink.repository;

import ru.promoit.shortlink.model.Notification;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class JsonNotificationRepository implements NotificationRepository {

    private final JsonDatabase database;

    public JsonNotificationRepository(JsonDatabase database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public void save(Notification notification) {
        Objects.requireNonNull(notification, "notification");
        database.update(data -> {
            data.getNotifications().removeIf(existing -> existing.id().equals(notification.id()));
            data.getNotifications().add(notification);
        });
    }

    @Override
    public List<Notification> findByUserId(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        return database.read().getNotifications().stream()
                .filter(notification -> notification.userId().equals(userId))
                .toList();
    }
}
