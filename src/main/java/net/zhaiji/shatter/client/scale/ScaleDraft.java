package net.zhaiji.shatter.client.scale;

import net.zhaiji.shatter.client.EditHistory;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ScaleDraft {
    public enum Mode {
        FOLLOW, GLOBAL, INDEPENDENT
    }

    private final ScreenIdentity screen;
    private final List<String> targets;
    private final Map<String, ScaleValue> original = new HashMap<>();
    private final Map<String, ScaleValue> values;
    private final Map<String, Double> remembered = new HashMap<>();
    private final int originalGuiSize;
    private int originalHudSize;
    private int guiSize;
    private int hudSize;
    private final EditHistory history = new EditHistory();
    private Snapshot dragStart;

    private record Snapshot(String target, Map<String, ScaleValue> values, Map<String, Double> remembered) {}

    ScaleDraft(ScreenIdentity screen, RuleSet rules, double guiMultiplier, double hudMultiplier, int guiSize, int hudSize) {
        this.screen = screen;
        this.targets = rules.targets(screen).stream()
                .filter(key -> !key.equals("hud") || screen == ScreenIdentity.HUD)
                .toList();
        for (String key : targets) {
            ScaleValue value = rules.override(key);
            if (value != null) {
                original.put(key, value);
            }
        }
        original.put("gui", new ScaleValue(RuleSet.validMultiplier(guiMultiplier) ? guiMultiplier : 1.0));
        original.put("hud", new ScaleValue(RuleSet.validMultiplier(hudMultiplier) ? hudMultiplier : 1.0));
        this.values = new HashMap<>(original);
        this.originalGuiSize = guiSize;
        this.originalHudSize = hudSize < 0 ? guiSize : hudSize;
        this.guiSize = originalGuiSize;
        this.hudSize = originalHudSize;
    }

    public List<String> targets() {
        return targets;
    }

    public String match() {
        return screen.match(values, null);
    }

    public String fallback(String key) {
        return screen.match(values, key);
    }

    public boolean explicit(String key) {
        return values.containsKey(key);
    }

    public Mode mode(String key) {
        ScaleValue value = values.get(key);
        if (value == null) {
            return Mode.FOLLOW;
        }
        return value.global() ? Mode.GLOBAL : Mode.INDEPENDENT;
    }

    public boolean canFollowGlobal(String key) {
        return !ScreenIdentity.global(key) && !key.startsWith("mod:") && targets.contains(key)
                && (mode(key) == Mode.GLOBAL || !ScreenIdentity.global(fallback(key)));
    }

    public double value(String key) {
        ScaleValue scale = values.get(explicit(key) ? key : fallback(key));
        return scale.global() ? values.get("gui").multiplier() : scale.multiplier();
    }

    public void set(String key, double multiplier) {
        if (!targets.contains(key) || !RuleSet.validMultiplier(multiplier)) {
            return;
        }
        ScaleValue next = new ScaleValue(multiplier);
        if (!next.equals(values.get(key))) {
            beforeEdit(key);
            values.put(key, next);
            remembered.remove(key);
        }
    }

    public Optional<Double> remembered(String key) {
        return Optional.ofNullable(remembered.get(key));
    }

    public void setMode(String key, Mode mode) {
        if (!targets.contains(key) || ScreenIdentity.global(key) || mode == mode(key) || mode == Mode.GLOBAL && !canFollowGlobal(key)) {
            return;
        }
        if (mode == Mode.INDEPENDENT) {
            separate(key);
            return;
        }
        beforeEdit(key);
        ScaleValue value = values.remove(key);
        if (value != null && !value.global()) {
            remembered.put(key, value.multiplier());
        }
        if (mode == Mode.GLOBAL) {
            values.put(key, ScaleValue.GLOBAL);
        }
    }

    void follow(String key) {
        setMode(key, Mode.FOLLOW);
    }

    void separate(String key) {
        if (targets.contains(key) && mode(key) != Mode.INDEPENDENT) {
            set(key, remembered(key).orElseGet(() -> value(key)));
        }
    }

    public int size(boolean hud) {
        return hud ? hudSize : guiSize;
    }

    public void setSize(boolean hud, int size) {
        if (size < 0 || hud != (screen == ScreenIdentity.HUD) || size == size(hud)) {
            return;
        }
        if (hud) {
            history.record(null, hudSizeOverride(), this::hudSizeOverride, this::restoreHudSize);
            hudSize = size;
        } else {
            history.record(null, guiSize, () -> guiSize, previous -> guiSize = previous);
            guiSize = size;
        }
    }

    // -1表示沿用尺寸基准；捕捉期间选项变更后，撤销也应回到新基准。
    public int hudSizeOverride() {
        return hudSizeChanged() ? hudSize : -1;
    }

    private void restoreHudSize(int override) {
        hudSize = override < 0 ? originalHudSize : override;
    }

    public void resumeHudSize(int baseline, int override) {
        if (screen == ScreenIdentity.HUD) {
            originalHudSize = baseline;
            restoreHudSize(override);
        }
    }

    public void acceptHudMultiplier(double multiplier) {
        if (screen == ScreenIdentity.HUD) {
            ScaleValue saved = new ScaleValue(multiplier);
            endDrag(false);
            original.put("hud", saved);
            values.put("hud", saved);
            history.forgetTarget("hud");
        }
    }

    public void syncHudSize(int size) {
        if (screen == ScreenIdentity.HUD && size >= 0) {
            hudSize = size;
        }
    }

    private Snapshot snapshot(String target) {
        return new Snapshot(target, Map.copyOf(values), Map.copyOf(remembered));
    }

    private void restore(Snapshot snapshot) {
        values.clear();
        values.putAll(snapshot.values());
        remembered.clear();
        remembered.putAll(snapshot.remembered());
    }

    private void beforeEdit(String target) {
        if (dragStart == null) {
            recordEdit(snapshot(target));
        }
    }

    private void recordEdit(Snapshot before) {
        history.record(before.target(), before, () -> snapshot(before.target()), this::restore);
    }

    public void beginDrag(String target) {
        dragStart = snapshot(target);
    }

    public void endDrag(boolean commit) {
        if (dragStart == null) {
            return;
        }
        if (!commit) {
            restore(dragStart);
        } else if (!dragStart.equals(snapshot(dragStart.target()))) {
            recordEdit(dragStart);
        }
        dragStart = null;
    }

    public Optional<String> undo() {
        return dragStart == null ? history.undo() : Optional.empty();
    }

    public Optional<String> redo() {
        return dragStart == null ? history.redo() : Optional.empty();
    }

    public boolean changed() {
        return guiSizeChanged() || hudSizeChanged() || !original.equals(values);
    }

    public boolean guiSizeChanged() {
        return guiSize != originalGuiSize;
    }

    public boolean changed(String key) {
        return !Objects.equals(original.get(key), values.get(key));
    }

    public boolean hudSizeChanged() {
        return hudSize != originalHudSize;
    }

    Map<String, ScaleValue> changes() {
        Map<String, ScaleValue> changes = new LinkedHashMap<>();
        for (String key : targets) {
            ScaleValue value = values.get(key);
            if (!Objects.equals(original.get(key), value)) {
                changes.put(key, value);
            }
        }
        return changes;
    }
}
