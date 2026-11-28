package ru.promoit.shortlink.service;

import ru.promoit.shortlink.model.User;

import java.util.Objects;

public record UserAccount(User user, boolean newUser) {

    public UserAccount {
        Objects.requireNonNull(user, "user");
    }
}
