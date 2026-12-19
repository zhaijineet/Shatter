package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.EditHistory;

public final class HudHistory {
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

    public void change(HudLayout next, String gesture, long now) {
        if (!layout.equals(next)) {
            edits.record(null, layout, this::current, restored -> layout = restored, gesture, now);
            layout = next;
        }
    }

    public void undo() {
        edits.undo();
    }

    public void redo() {
        edits.redo();
    }
}
