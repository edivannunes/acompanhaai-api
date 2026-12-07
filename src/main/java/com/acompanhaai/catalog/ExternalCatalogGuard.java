package com.acompanhaai.catalog;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
public class ExternalCatalogGuard {

    private static final int OPEN_AFTER = 5;
    private static final long OPEN_FOR_MS = 30_000;

    private final AtomicInteger failures = new AtomicInteger();
    private volatile long openUntil;

    public boolean allow() {
        return System.currentTimeMillis() >= openUntil;
    }

    public void success() {
        failures.set(0);
    }

    public void failure() {
        if (failures.incrementAndGet() >= OPEN_AFTER) {
            openUntil = System.currentTimeMillis() + OPEN_FOR_MS;
            failures.set(0);
        }
    }
}
