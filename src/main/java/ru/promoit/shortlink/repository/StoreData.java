package ru.promoit.shortlink.repository;

import ru.promoit.shortlink.model.Notification;
import ru.promoit.shortlink.model.ShortLink;
import ru.promoit.shortlink.model.User;

import java.util.ArrayList;
import java.util.List;

final class StoreData {

    private List<User> users = new ArrayList<>();
    private List<ShortLink> links = new ArrayList<>();
    private List<Notification> notifications = new ArrayList<>();

    public List<User> getUsers() {
        return users;
    }

    public void setUsers(List<User> users) {
        this.users = users == null ? new ArrayList<>() : new ArrayList<>(users);
    }

    public List<ShortLink> getLinks() {
        return links;
    }

    public void setLinks(List<ShortLink> links) {
        this.links = links == null ? new ArrayList<>() : new ArrayList<>(links);
    }

    public List<Notification> getNotifications() {
        return notifications;
    }

    public void setNotifications(List<Notification> notifications) {
        this.notifications = notifications == null ? new ArrayList<>() : new ArrayList<>(notifications);
    }
}
