package ru.promoit.shortlink.console;

import ru.promoit.shortlink.model.Notification;
import ru.promoit.shortlink.model.NotificationType;
import ru.promoit.shortlink.model.ShortLink;
import ru.promoit.shortlink.service.AccessDeniedException;
import ru.promoit.shortlink.service.CreatedLink;
import ru.promoit.shortlink.service.ShortLinkService;

import java.io.InputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.Objects;
import java.util.Scanner;

public final class ConsoleApp {

    private final ShortLinkService links;
    private final String linkTtl;
    private final Scanner input;
    private final PrintStream out;
    private boolean running = true;

    public ConsoleApp(ShortLinkService links, String linkTtl, InputStream input, PrintStream out) {
        this.links = Objects.requireNonNull(links, "links");
        this.linkTtl = Objects.requireNonNull(linkTtl, "linkTtl");
        this.input = new Scanner(Objects.requireNonNull(input, "input"));
        this.out = Objects.requireNonNull(out, "out");
    }

    public void run() {
        out.println("Сервис коротких ссылок");
        out.println("Срок жизни ссылки: " + linkTtl);
        out.println("Пример: пункт 1, адрес https://example.com, лимит 2.");
        while (running) {
            out.println();
            out.println("1. Создать ссылку");
            out.println("2. Мои ссылки");
            out.println("3. Перейти по ссылке");
            out.println("4. Изменить лимит");
            out.println("5. Удалить ссылку");
            out.println("6. Уведомления");
            out.println("0. Выход");
            String choice = readLine("Выберите действие:");
            if (choice == null) {
                break;
            }
            switch (choice) {
                case "1" -> safely(this::create);
                case "2" -> safely(this::list);
                case "3" -> safely(this::open);
                case "4" -> safely(this::changeLimit);
                case "5" -> safely(this::delete);
                case "6" -> safely(this::notifications);
                case "0" -> {
                    out.println("До свидания.");
                    running = false;
                }
                default -> out.println("Неизвестная команда.");
            }
        }
    }

    private void create() {
        String url = readLine("Длинный адрес:");
        String limitRaw = readLine("Лимит переходов (пусто — без лимита):");
        if (url == null || limitRaw == null) {
            return;
        }
        CreatedLink created = links.create(url, parseLimit(limitRaw));
        out.println("Короткая ссылка: " + links.shortUrl(created.link()));
        if (created.newUser()) {
            out.println("Ваш идентификатор: " + created.owner().id());
        }
    }

    private void list() {
        List<ShortLink> mine = links.listMine();
        if (mine.isEmpty()) {
            out.println("У вас пока нет ссылок.");
            return;
        }
        for (ShortLink link : mine) {
            out.println(links.shortUrl(link));
            out.println("Адрес: " + link.originalUrl());
            out.println("Переходы: " + clicks(link));
            out.println("Действует до: " + link.expiresAt());
            out.println();
        }
    }

    private void open() {
        String code = readLine("Код или короткая ссылка:");
        if (code == null) {
            return;
        }
        ShortLink link = links.open(code);
        out.println("Открыт адрес: " + link.originalUrl());
    }

    private void changeLimit() {
        String code = readLine("Код ссылки:");
        String limitRaw = readLine("Новый лимит (пусто — снять лимит):");
        if (code == null || limitRaw == null) {
            return;
        }
        ShortLink link = links.changeClickLimit(code, parseLimit(limitRaw));
        String limit = link.clickLimit() == null ? "без лимита" : link.clickLimit().toString();
        out.println("Лимит обновлён: " + limit);
    }

    private void delete() {
        String code = readLine("Код ссылки:");
        if (code == null) {
            return;
        }
        links.delete(code);
        out.println("Ссылка удалена.");
    }

    private void notifications() {
        List<Notification> fresh = links.readNewNotifications();
        if (fresh.isEmpty()) {
            out.println("Новых уведомлений нет.");
            return;
        }
        for (Notification notification : fresh) {
            out.println(label(notification.type()) + ". " + notification.message());
        }
    }

    private void safely(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException | AccessDeniedException exception) {
            out.println(exception.getMessage());
        }
    }

    private String readLine(String prompt) {
        out.println(prompt);
        if (!running || !input.hasNextLine()) {
            running = false;
            return null;
        }
        return input.nextLine().trim();
    }

    private static Integer parseLimit(String raw) {
        if (raw.isBlank()) {
            return null;
        }
        try {
            int value = Integer.parseInt(raw);
            if (value < 1) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Лимит переходов должен быть больше нуля");
        }
    }

    private static String clicks(ShortLink link) {
        if (link.clickLimit() == null) {
            return link.clickCount() + ", без лимита";
        }
        return link.clickCount() + " из " + link.clickLimit();
    }

    private static String label(NotificationType type) {
        return switch (type) {
            case LIMIT_REACHED -> "Лимит";
            case EXPIRED -> "Срок";
        };
    }
}
