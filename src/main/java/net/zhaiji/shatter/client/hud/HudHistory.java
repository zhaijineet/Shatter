package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.EditHistory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class HudHistory {
    public record ListEdit(String action, List<String> targets) {
    }

    private final EditHistory edits = new EditHistory();
    private HudLayout layout;

    public HudHistory(HudLayout layout) {
        this.layout = layout;
    }

    public HudLayout current() {
        return layout;
    }

    public boolean canUndo() {
        return edits.canUndo();
    }

    public boolean canRedo() {
        return edits.canRedo();
    }

    public void separate() {
        edits.separate();
    }

    public ListEdit listEdit(HudLayout next) {
        Set<String> candidates = layout.savedIds();
        candidates.addAll(next.savedIds());
        List<String> targets = new ArrayList<>();
        Set<String> actions = new HashSet<>();
        for (String id : candidates) {
            boolean visibility = layout.explicitlyHidden(id) != next.explicitlyHidden(id);
            boolean lock = layout.rule(id).locked() != next.rule(id).locked();
            boolean rename = !layout.groupName(id).equals(next.groupName(id));
            if (visibility || lock || rename) {
                targets.add(id);
            }
            if (visibility) {
                actions.add(next.explicitlyHidden(id) ? "hide" : "show");
            }
            if (lock) {
                actions.add(next.rule(id).locked() ? "lock" : "unlock");
            }
            if (rename) {
                actions.add("rename");
            }
        }
        return new ListEdit(actions.size() == 1 ? actions.iterator().next() : "edit", List.copyOf(targets));
    }

    public void change(HudLayout next, String gesture, long now) {
        change(next, gesture, now, null);
    }

    public void change(HudLayout next, String gesture, long now, String description) {
        if (!layout.equals(next)) {
            edits.record(description, layout, this::current, restored -> layout = restored, gesture, now);
            layout = next;
        }
    }

    public Optional<String> undo() {
        return edits.undo();
    }

    public Optional<String> redo() {
        return edits.redo();
    }
}
