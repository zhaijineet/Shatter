package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 在同一帧的HUD逻辑坐标下编辑布局，不使用编辑器本身的GUI倍率。
 */
public record HudSpace(Map<String, HudBox> bounds, int width, int height, String editingGroup) {
    public HudSpace(Map<String, HudBox> bounds, int width, int height) {
        this(bounds, width, height, "");
    }

    public HudSpace snapshot() {
        return new HudSpace(Map.copyOf(bounds), width, height, editingGroup);
    }

    public double unit(HudLayout layout) {
        return editingGroup.isEmpty() ? 1 : layout.rule(editingGroup).scale();
    }

    public double scale(HudLayout layout, String id) {
        return layout.rule(id).scale() * unit(layout);
    }

    public HudLayout apply(HudLayout layout, Map<String, HudRule> changes) {
        HudLayout next = layout.update(changes);
        if (!editingGroup.isEmpty() && next != layout) {
            // 组外框可能在成员移动时伸缩，抵消锚点引起的原点漂移。
            HudTransform before = transform(layout, editingGroup);
            HudTransform after = transform(next, editingGroup);
            if (!before.equals(after)) {
                HudRule rule = layout.rule(editingGroup);
                double horizontal = rule.offsetX() + before.offsetX() - after.offsetX();
                double vertical = rule.offsetY() + before.offsetY() - after.offsetY();
                if (Math.abs(horizontal) > HudRule.MAX_OFFSET || Math.abs(vertical) > HudRule.MAX_OFFSET) {
                    return layout;
                }
                next = next.update(Map.of(editingGroup, rule.offset(horizontal, vertical)));
            }
        }
        return protectLocked(layout, next);
    }

    public HudTransform transform(HudLayout layout, String id) {
        return layout.transform(id, bounds, width, height);
    }

    public HudBox box(HudLayout layout, String id) {
        HudBox source = layout.source(id, bounds);
        return source == null ? null : source.transform(transform(layout, id));
    }

    public HudBox union(HudLayout layout, Collection<String> selection) {
        HudBox range = null;
        for (String id : selection) {
            HudBox box = box(layout, id);
            if (box != null) {
                range = range == null ? box : range.union(box);
            }
        }
        return range;
    }

    public HudLayout protectLocked(HudLayout before, HudLayout after) {
        if (before == after) {
            return after;
        }
        // 先补偿上游跟随项，再计算下游的相对偏移，避免多级锁重复抵消位移。
        for (String id : after.lockedFollowers()) {
            HudRule previous = before.rule(id);
            if (!previous.locked() || !previous.parent().equals(after.rule(id).parent())) {
                continue;
            }
            HudTransform original = transform(before, previous.parent());
            HudTransform moved = transform(after, previous.parent());
            HudBox parent = before.source(previous.parent(), bounds);
            HudBox updated = after.source(previous.parent(), bounds);
            if (original.equals(moved) && Objects.equals(parent, updated)) {
                continue;
            }
            double horizontal = previous.offsetX() + original.horizontal(parent == null ? 0 : parent.centerX())
                    - moved.horizontal(updated == null ? 0 : updated.centerX());
            double vertical = previous.offsetY() + original.vertical(parent == null ? 0 : parent.centerY())
                    - moved.vertical(updated == null ? 0 : updated.centerY());
            if (Math.abs(horizontal) > HudRule.MAX_OFFSET || Math.abs(vertical) > HudRule.MAX_OFFSET) {
                return before;
            }
            HudRule corrected = previous.offset(horizontal, vertical);
            if (!corrected.equals(after.rule(id))) {
                after = after.update(Map.of(id, corrected));
            }
        }
        return after;
    }

    private List<String> movable(HudLayout layout, Collection<String> selection) {
        if (!editingGroup.isEmpty()) {
            return selection.stream().filter(layout.members(editingGroup)::contains).filter(id -> !layout.locked(id)).distinct().toList();
        }
        List<String> unlocked = selection.stream().filter(id -> !layout.locked(id)).toList();
        return unlocked.stream().map(id -> layout.adjustmentRoot(id, unlocked)).distinct().toList();
    }

    public HudLayout move(HudLayout layout, Collection<String> selection, double horizontal, double vertical) {
        Map<String, HudRule> changes = new LinkedHashMap<>();
        for (String id : movable(layout, selection)) {
            HudRule rule = layout.rule(id);
            changes.put(id, rule.offset(rule.offsetX() + horizontal / unit(layout), rule.offsetY() + vertical / unit(layout)));
        }
        return apply(layout, changes);
    }

    public HudBox resizeBounds(HudLayout layout, Collection<String> roots) {
        if (roots.isEmpty() || roots.stream().anyMatch(id -> layout.source(id, bounds) == null)) {
            return null;
        }
        return union(layout, roots);
    }

    public boolean outside(HudLayout layout, Collection<String> roots) {
        HudBox box = resizeBounds(layout, roots);
        // 贴边缩放时，支点变换可能让边界多出极小的浮点余量。
        double tolerance = 1.0E-9;
        return box != null && (box.left() < -tolerance || box.right() > width + tolerance
                || box.top() < -tolerance || box.bottom() > height + tolerance);
    }

    public HudLayout resizeToPercent(HudLayout initial, List<String> selection, int percent) {
        List<String> roots = movable(initial, selection);
        if (roots.isEmpty()) {
            return initial;
        }
        double scale = scale(initial, roots.getFirst());
        int target = Math.clamp(percent, 25, 400);
        if (Math.round(scale * 100) == target) {
            return initial;
        }
        return resize(initial, roots, target / (scale * 100), union(initial, roots), null);
    }

    public HudLayout resize(HudLayout layout, Collection<String> selection, double factor) {
        List<String> roots = movable(layout, selection);
        return resize(layout, roots, factor, union(layout, roots), null);
    }

    public HudLayout resizeFromCorner(HudLayout layout, Collection<String> selection, HudBox range,
                                      HudBox.Corner corner, double dragX, double dragY) {
        return resize(layout, movable(layout, selection), corner.factor(range, dragX, dragY), range, corner);
    }

    private HudLayout resize(HudLayout layout, Collection<String> roots, double factor, HudBox range, HudBox.Corner corner) {
        if (!Double.isFinite(factor) || roots.isEmpty()) {
            return layout;
        }
        // 所有共同缩放的成员使用同一个倍率，避免个别元素触及上下限时选框继续移动。
        for (String id : roots) {
            double scale = scale(layout, id);
            factor = Math.clamp(factor, 0.25 / scale, 4.0 / scale);
            for (String member : layout.members(id)) {
                scale = layout.rule(member).scale() * layout.rule(id).scale();
                factor = Math.clamp(factor, 0.25 / scale, 4.0 / scale);
            }
        }
        if (factor == 1) {
            return layout;
        }
        Map<String, HudRule> changes = new LinkedHashMap<>();
        double unit = unit(layout);
        for (String id : roots) {
            HudRule rule = layout.rule(id);
            double scaled = rule.scale() * factor;
            // 只消除整数百分比附近的乘除误差；组内显示的是乘上组合倍率后的值。
            double rounded = Math.rint(scaled * 100) / 100;
            if (Math.abs(scaled - rounded) >= 1.0E-12 && unit != 1) {
                rounded = Math.rint(scaled * unit * 100) / 100 / unit;
            }
            changes.put(id, rule.scale(Math.abs(scaled - rounded) < 1.0E-12 ? rounded : scaled));
        }
        HudLayout resized = apply(layout, changes);
        if (resized == layout || range == null || corner == null && roots.size() == 1) {
            return resized;
        }
        double pivotX = corner == null ? range.centerX() : corner.pivotX(range);
        double pivotY = corner == null ? range.centerY() : corner.pivotY(range);
        for (String id : roots) {
            HudBox before = box(layout, id);
            HudBox after = box(resized, id);
            if (before != null && after != null) {
                double horizontal = pivotX + (before.centerX() - pivotX) * factor - after.centerX();
                double vertical = pivotY + (before.centerY() - pivotY) * factor - after.centerY();
                HudRule rule = resized.rule(id);
                changes.put(id, rule.offset(rule.offsetX() + horizontal / unit(layout), rule.offsetY() + vertical / unit(layout)));
            }
        }
        return apply(layout, changes);
    }

    public HudLayout position(HudLayout layout, String id, Anchor anchor) {
        String root = layout.root(id);
        HudRule rule = layout.rule(root);
        if (!editingGroup.isEmpty() || rule.locked() || rule.link() == Link.FOLLOW) {
            return layout;
        }
        HudRule positioned = new HudRule(anchor, 0, 0, rule.scale(), false, Link.NONE, "");
        return protectLocked(layout, layout.update(Map.of(root, positioned)));
    }

    public HudLayout anchor(HudLayout layout, String id, Anchor anchor) {
        if (layout.locked(id)) {
            return layout;
        }
        HudRule previous = layout.rule(id);
        HudBox before = box(layout, id);
        HudRule rule = new HudRule(anchor, 0, 0, transform(layout, id).scale(), previous.locked(), Link.NONE, "");
        if (before == null) {
            return anchor == Anchor.NATIVE ? layout.update(Map.of(id, rule.offset(previous.offsetX(), previous.offsetY()))) : layout;
        }
        HudBox after = box(layout.update(Map.of(id, rule)), id);
        return layout.update(Map.of(id, rule.offset(before.left() - after.left(), before.top() - after.top())));
    }

    public HudLayout link(HudLayout layout, Collection<String> selection, String parent, Link link) {
        HudBox target = box(layout, parent);
        if (link == Link.GROUP) {
            var members = new LinkedHashSet<>(selection);
            members.add(parent);
            return HudGroups.create(this, layout, members);
        }
        if (target == null) {
            return layout;
        }
        Map<String, HudRule> changes = new LinkedHashMap<>();
        for (String id : selection) {
            if (id.equals(parent) || layout.locked(id)) {
                continue;
            }
            HudBox before = box(layout, id);
            if (before != null) {
                changes.put(id, new HudRule(Anchor.NATIVE, 0, 0, transform(layout, id).scale(), false, link, parent)
                        .offset(before.centerX() - target.centerX(), before.centerY() - target.centerY()));
            }
        }
        return protectLocked(layout, layout.update(changes));
    }
}
