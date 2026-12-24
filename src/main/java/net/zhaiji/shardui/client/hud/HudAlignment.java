package net.zhaiji.shardui.client.hud;

import net.zhaiji.shardui.client.hud.HudRule.Link;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HudAlignment {
    public enum Action {
        LEFT, CENTER_X, RIGHT, TOP, CENTER_Y, BOTTOM,
        DISTRIBUTE_X, DISTRIBUTE_Y, GAP_X, GAP_Y, MATCH_WIDTH, MATCH_HEIGHT
    }

    public enum Reference { SELECTION, FIRST, SCREEN, LOCKED }

    private static final double TOLERANCE = 1.0E-8;
    private final HudSpace space;
    private final HudLayout layout;
    private final Action action;
    private final boolean horizontal;
    private final Map<String, HudBox> boxes = new LinkedHashMap<>();
    private final Map<String, HudRule> changes = new LinkedHashMap<>();

    private HudAlignment(HudSpace space, HudLayout layout, Action action) {
        this.space = space;
        this.layout = layout;
        this.action = action;
        this.horizontal = switch (action) {
            case LEFT, CENTER_X, RIGHT, DISTRIBUTE_X, GAP_X, MATCH_WIDTH -> true;
            default -> false;
        };
    }

    public static HudLayout apply(HudSpace space, HudLayout layout, List<String> selection, boolean editingGroup,
                                  Action action, Reference reference, String referenceId, double gap) {
        if (action == null || selection == null || selection.isEmpty() || selection.stream().anyMatch(id -> id == null || id.isEmpty())
                || editingGroup == space.editingGroup().isEmpty()) {
            throw error("selection");
        }
        if (reference == null) {
            throw error("reference");
        }
        if (space.width() <= 0 || space.height() <= 0) {
            throw error("bounds");
        }
        HudAlignment alignment = new HudAlignment(space, layout, action);
        alignment.collect(selection, editingGroup);
        if ((action == Action.MATCH_WIDTH || action == Action.MATCH_HEIGHT) && reference != Reference.LOCKED) {
            reference = Reference.FIRST;
            String first = selection.getFirst();
            if (editingGroup && !layout.members(space.editingGroup()).contains(first)) {
                throw error("reference");
            }
            // 锁定的位置跟随项会补偿上级变化，只排除仍会牵动首项的上级。
            for (HudRule rule = layout.effective(first); !rule.parent().isEmpty(); rule = layout.effective(rule.parent())) {
                if (rule.link() == Link.FOLLOW && rule.locked()) {
                    break;
                }
                alignment.boxes.remove(rule.parent());
            }
            referenceId = first;
        } else if (reference == Reference.FIRST) {
            referenceId = firstReference(layout, selection, editingGroup);
        }
        return alignment.arrange(reference, referenceId, gap);
    }

    public static String firstReference(HudLayout layout, List<String> selection, boolean editingGroup) {
        if (selection.isEmpty()) {
            return "";
        }
        String first = selection.getFirst();
        if (editingGroup) {
            return first;
        }
        String root = layout.adjustmentRoot(first, selection);
        for (String id : selection) {
            if (layout.rule(id).link() != Link.FULL && layout.root(id).equals(root)) {
                return root;
            }
        }
        return first;
    }

    private void collect(List<String> selection, boolean editingGroup) {
        List<String> candidates = selection.stream().filter(id -> layout.rule(id).link() != Link.FULL)
                .filter(id -> !editingGroup || layout.members(space.editingGroup()).contains(id)).toList();
        for (String id : candidates) {
            String root = editingGroup ? id : layout.adjustmentRoot(id, candidates);
            boxes.computeIfAbsent(root, this::measure);
        }
        if (boxes.isEmpty()) {
            throw error("selection");
        }
        if (boxes.keySet().stream().allMatch(layout::locked)) {
            throw error("locked");
        }
    }

    private HudBox measure(String id) {
        for (String current = id; !current.isEmpty(); current = layout.effective(current).parent()) {
            if (!layout.available(current) || layout.rule(current).link() != layout.effective(current).link()
                    || layout.source(current, space.bounds()) == null
                    || !space.bounds().keySet().containsAll(layout.members(current))) {
                throw error("bounds");
            }
        }
        HudBox box = space.box(layout, id);
        if (!Double.isFinite(box.width()) || !Double.isFinite(box.height()) || box.width() <= 0 || box.height() <= 0) {
            throw error("bounds");
        }
        return box;
    }

    private HudLayout arrange(Reference reference, String referenceId, double gap) {
        String anchor = "";
        if (reference == Reference.FIRST || reference == Reference.LOCKED) {
            if (referenceId == null || referenceId.isEmpty() || reference == Reference.LOCKED && !layout.locked(referenceId)) {
                throw error("reference");
            }
            anchor = referenceId;
            boxes.computeIfAbsent(anchor, this::measure);
        }
        if (boxes.size() < 2 && reference != Reference.SCREEN) {
            throw error("selection");
        }
        HudBox range = reference == Reference.SCREEN ? new HudBox(0, 0, space.width(), space.height())
                : boxes.values().stream().reduce(HudBox::union).orElseThrow();
        switch (action) {
            case DISTRIBUTE_X, DISTRIBUTE_Y, GAP_X, GAP_Y -> distribute(range, reference, anchor, gap);
            default -> align(anchor.isEmpty() ? range : boxes.get(anchor));
        }
        HudLayout next = space.apply(layout, changes);
        if (next == layout && !changes.isEmpty()) {
            throw error("range");
        }
        return next;
    }

    private void align(HudBox target) {
        for (var entry : boxes.entrySet()) {
            String id = entry.getKey();
            if (layout.locked(id)) {
                continue;
            }
            HudBox box = entry.getValue();
            switch (action) {
                case MATCH_WIDTH, MATCH_HEIGHT -> {
                    HudRule rule = layout.rule(id);
                    double requested = rule.scale() * (size(target) / size(box));
                    double scale = layout.clampScale(id, requested);
                    if (!Double.isFinite(requested) || Math.abs(requested - scale) > 1.0E-12) {
                        throw error("range");
                    }
                    if (Math.abs(scale - rule.scale()) > 1.0E-12) {
                        changes.put(id, rule.scale(scale));
                    }
                }
                case LEFT, TOP -> move(id, start(target) - start(box));
                case CENTER_X, CENTER_Y -> move(id, start(target) - start(box) + (size(target) - size(box)) / 2);
                case RIGHT, BOTTOM -> move(id, start(target) - start(box) + size(target) - size(box));
                default -> throw new IllegalStateException();
            }
        }
    }

    private void distribute(HudBox range, Reference reference, String anchor, double gap) {
        if (boxes.size() < 2) {
            throw error("selection");
        }
        var ordered = boxes.entrySet().stream().sorted(Comparator.comparingDouble(entry -> start(entry.getValue()))).toList();
        double occupied = boxes.values().stream().mapToDouble(this::size).sum();
        int intervals = boxes.size() - 1;
        boolean fixed = action == Action.GAP_X || action == Action.GAP_Y;
        if (!fixed) {
            gap = (size(range) - occupied) / intervals;
        }
        if (!Double.isFinite(gap) || gap < (fixed ? 0 : -TOLERANCE)) {
            throw error("gap");
        }
        gap = Math.max(0, gap);
        double length = occupied + gap * intervals;
        double position = start(range);
        if (!anchor.isEmpty()) {
            // 参照项可能位于队列中间，从它原来的起边反推第一项的位置。
            position = start(boxes.get(anchor));
            for (var entry : ordered) {
                if (entry.getKey().equals(anchor)) {
                    break;
                }
                position -= size(entry.getValue()) + gap;
            }
        } else if (reference == Reference.SCREEN) {
            position = (size(range) - length) / 2;
        }
        if (position < -TOLERANCE || position + length > (horizontal ? space.width() : space.height()) + TOLERANCE) {
            throw error("gap");
        }
        for (var entry : ordered) {
            HudBox box = entry.getValue();
            move(entry.getKey(), position - start(box));
            position += size(box) + gap;
        }
    }

    private double start(HudBox box) {
        return horizontal ? box.left() : box.top();
    }

    private double size(HudBox box) {
        return horizontal ? box.width() : box.height();
    }

    private void move(String id, double distance) {
        if (Math.abs(distance) <= TOLERANCE) {
            return;
        }
        if (layout.locked(id)) {
            throw error("gap");
        }
        HudRule rule = layout.rule(id);
        double offset = (horizontal ? rule.offsetX() : rule.offsetY()) + distance / space.unit(layout);
        if (!Double.isFinite(offset) || Math.abs(offset) > HudRule.MAX_OFFSET) {
            throw error("range");
        }
        changes.put(id, horizontal ? rule.offset(offset, rule.offsetY()) : rule.offset(rule.offsetX(), offset));
    }

    private static IllegalArgumentException error(String reason) {
        return new IllegalArgumentException("shardui.hud.align.error." + reason);
    }
}
