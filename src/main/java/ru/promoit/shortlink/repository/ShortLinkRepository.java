package ru.promoit.shortlink.repository;

import ru.promoit.shortlink.model.ShortLink;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShortLinkRepository {

    void save(ShortLink link);

    Optional<ShortLink> findByCode(String code);

    List<ShortLink> findByOwnerId(UUID ownerId);

    List<ShortLink> findAll();

    void deleteByCode(String code);
}
