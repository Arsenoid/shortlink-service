package ru.promoit.shortlink.service;

import ru.promoit.shortlink.model.ShortLink;
import ru.promoit.shortlink.model.User;

import java.util.Objects;

public record CreatedLink(ShortLink link, User owner, boolean newUser) {

    public CreatedLink {
        Objects.requireNonNull(link, "link");
        Objects.requireNonNull(owner, "owner");
    }
}
