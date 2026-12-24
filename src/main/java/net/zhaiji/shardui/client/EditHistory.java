package net.zhaiji.shardui.client;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 缩放和布局共用同一条时间线，每一步只保存发生变化的那部分草稿。
 */
public final class EditHistory {
    private record Edit<T>(String target, T value, Supplier<T> capture, Consumer<T> restore) {
        private Edit<T> exchange() {
            T current = capture.get();
            restore.accept(value);
            return new Edit<>(target, current, capture, restore);
        }
    }

    private final Deque<Edit<?>> undo = new ArrayDeque<>();
    private final Deque<Edit<?>> redo = new ArrayDeque<>();
    private String previous = "";
    private long lastChange;

    public <T> void record(String target, T before, Supplier<T> capture, Consumer<T> restore) {
        record(target, before, capture, restore, "", 0);
    }

    public <T> void record(String target, T before, Supplier<T> capture, Consumer<T> restore, String gesture, long now) {
        if (gesture.isEmpty() || !gesture.equals(previous) || now - lastChange > 550) {
            if (undo.size() == 100) {
                undo.removeLast();
            }
            undo.push(new Edit<>(target, before, capture, restore));
        }
        previous = gesture;
        lastChange = now;
        redo.clear();
    }

    public void separate() {
        previous = "";
    }

    public void forgetTarget(String target) {
        undo.removeIf(edit -> target.equals(edit.target()));
        redo.removeIf(edit -> target.equals(edit.target()));
        separate();
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    public Optional<String> undo() {
        return move(undo, redo);
    }

    public Optional<String> redo() {
        return move(redo, undo);
    }

    private Optional<String> move(Deque<Edit<?>> from, Deque<Edit<?>> to) {
        if (from.isEmpty()) {
            return Optional.empty();
        }
        separate();
        Edit<?> next = from.pop();
        to.push(next.exchange());
        return Optional.ofNullable(next.target());
    }
}
