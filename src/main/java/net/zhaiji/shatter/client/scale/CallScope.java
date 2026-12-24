package net.zhaiji.shatter.client.scale;

import org.jetbrains.annotations.Nullable;

final class CallScope<Value> {
    private final ThreadLocal<Value> current = new ThreadLocal<>();

    @Nullable
    Value current() {
        return current.get();
    }

    void run(@Nullable Value value, Runnable action) {
        Value previous = current.get();
        if (previous == value) {
            action.run();
            return;
        }
        current.set(value);
        try {
            action.run();
        } finally {
            if (previous == null) {
                current.remove();
            } else {
                current.set(previous);
            }
        }
    }
}
