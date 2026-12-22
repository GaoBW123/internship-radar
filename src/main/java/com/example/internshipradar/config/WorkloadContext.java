package com.example.internshipradar.config;

import java.util.function.Supplier;

public final class WorkloadContext {

    private static final ThreadLocal<WorkloadPool> CURRENT = new ThreadLocal<>();

    private WorkloadContext() {
    }

    public static WorkloadPool current() {
        WorkloadPool pool = CURRENT.get();
        return pool == null ? WorkloadPool.WEB_READ : pool;
    }

    public static <T> T call(WorkloadPool pool, Supplier<T> action) {
        WorkloadPool previous = CURRENT.get();
        CURRENT.set(pool);
        try {
            return action.get();
        } finally {
            restore(previous);
        }
    }

    public static void run(WorkloadPool pool, Runnable action) {
        call(pool, () -> {
            action.run();
            return null;
        });
    }

    private static void restore(WorkloadPool previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }
}
