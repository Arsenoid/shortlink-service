package ru.promoit.shortlink.repository;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

public final class JsonDatabase {

    private final Path file;
    private final ObjectMapper mapper;
    private final Object lock = new Object();

    public JsonDatabase(Path file) {
        this.file = file.toAbsolutePath().normalize();
        this.mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        synchronized (lock) {
            if (Files.notExists(this.file)) {
                save(new StoreData());
            } else {
                load();
            }
        }
    }

    public Path file() {
        return file;
    }

    public StoreData read() {
        synchronized (lock) {
            return load();
        }
    }

    public void update(Consumer<StoreData> action) {
        synchronized (lock) {
            StoreData data = load();
            action.accept(data);
            save(data);
        }
    }

    private StoreData load() {
        try {
            if (Files.notExists(file) || Files.size(file) == 0) {
                return new StoreData();
            }
            return mapper.readValue(file.toFile(), StoreData.class);
        } catch (IOException exception) {
            throw new StorageException("Не удалось прочитать " + file, exception);
        }
    }

    private void save(StoreData data) {
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            mapper.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), data);
        } catch (IOException exception) {
            throw new StorageException("Не удалось записать " + file, exception);
        }
    }
}
