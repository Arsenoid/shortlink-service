package ru.promoit.shortlink.repository;

import ru.promoit.shortlink.model.Notification;

import java.util.List;
import java.util.UUID;

public interface NotificationRepository {

    void save(Notification notification);

    List<Notification> findByUserId(UUID userId);
}
