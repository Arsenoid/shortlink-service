package ru.promoit.shortlink.redirect;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.Objects;

public final class BrowserRedirector implements UrlRedirector {

    @Override
    public void open(URI uri) {
        Objects.requireNonNull(uri, "uri");
        try {
            Desktop.getDesktop().browse(uri);
        } catch (IOException | UnsupportedOperationException exception) {
            throw new IllegalStateException("Не удалось открыть ссылку в браузере", exception);
        }
    }
}
