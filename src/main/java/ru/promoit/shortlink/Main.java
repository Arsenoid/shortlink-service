package ru.promoit.shortlink;

import ru.promoit.shortlink.config.AppConfig;
import ru.promoit.shortlink.repository.JsonDatabase;

import java.nio.file.Path;

public final class Main {

    public static void main(String[] args) {
        AppConfig config = AppConfig.load();
        JsonDatabase database = new JsonDatabase(config.dataFile());
        System.out.println("Сервис коротких ссылок");
        System.out.println("Префикс: " + config.shortLinkPrefix());
        System.out.println("Срок жизни ссылки: " + config.linkTtlRaw());
        System.out.println("Интервал очистки: " + config.cleanupIntervalRaw());
        System.out.println("Файл данных: " + database.file());
        System.out.println("Файл пользователя: " + absolute(config.userIdFile()));
    }

    private static Path absolute(Path path) {
        return path.toAbsolutePath().normalize();
    }
}
