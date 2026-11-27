package ru.promoit.shortlink.repository;

import ru.promoit.shortlink.model.User;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    void save(User user);

    Optional<User> findById(UUID id);
}
