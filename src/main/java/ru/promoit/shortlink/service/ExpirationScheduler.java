package ru.promoit.shortlink.service;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class ExpirationScheduler implements AutoCloseable {

    private final ScheduledExecutorService executor;

    public ExpirationScheduler(ExpirationService expiration, Duration interval) {
        Objects.requireNonNull(expiration, "expiration");
        if (interval == null || interval.isZero() || interval.isNegative()) {
            throw new IllegalArgumentException("Интервал очистки должен быть больше нуля");
        }
        this.executor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "shortlink-expiration");
            thread.setDaemon(true);
            return thread;
        });
        long period = Math.max(interval.toMillis(), 1);
        executor.scheduleWithFixedDelay(() -> run(expiration), 0, period, TimeUnit.MILLISECONDS);
    }

    @Override
    public void close() {
        executor.shutdownNow();
        try {
            executor.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static void run(ExpirationService expiration) {
        try {
            expiration.removeExpired();
        } catch (RuntimeException exception) {
            // Следующий запуск повторит очистку. Ошибка хранилища не должна останавливать планировщик.
        }
    }
}
