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
        return layout.rule(id).link() == Link.FULL ? transform(layout, id).scale() : layout.rule(id).scale() * unit(layout);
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

    public HudBox source(HudLayout layout, String id) {
        return layout.source(id, bounds);
    }

    public HudBox box(HudLayout layout, String id) {
        HudBox source = source(layout, id);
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
            factor = layout.limitScale(id, scale(layout, id), factor);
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
        HudRule positioned = new HudRule(anchor, 0, 0, rule.scale(), rule.opacity(), false, Link.NONE, "");
        return protectLocked(layout, layout.update(Map.of(root, positioned)));
    }

    public enum RestoreStatus { READY, UNCHANGED, LOCKED, GROUPED, UNAVAILABLE, CYCLE, SCALE, UNMEASURED }

    private record Restoration(RestoreStatus status, HudLayout layout) {}

    public RestoreStatus restoreStatus(HudLayout layout, String id) {
        return restoration(layout, id).status();
    }

    /**
     * 仅恢复指定元素的注册关系，跳过不能恢复的项，并让调用者一次记录整批历史。
     */
    public HudLayout restoreBindings(HudLayout layout, Collection<String> ids) {
        // 先从旧目标移走下游，避免上游恢复时连带改变下游需要保留的独立倍率。
        HudLayout restored = layout;
        for (String id : layout.downstreamFirst(ids)) {
            restored = restoration(restored, id).layout();
        }
        return restored;
    }

    private Restoration restoration(HudLayout layout, String id) {
        HudRule binding = layout.registeredBinding(id);
        if (binding.link() == Link.NONE || binding.equals(layout.rule(id))) {
            return new Restoration(RestoreStatus.UNCHANGED, layout);
        }
        if (!layout.available(id) || !layout.available(binding.parent())) {
            return new Restoration(RestoreStatus.UNAVAILABLE, layout);
        }
        if (layout.rule(id).link() == Link.GROUP) {
            return new Restoration(RestoreStatus.GROUPED, layout);
        }
        if (layout.bindingLocked(id, binding.parent())) {
            return new Restoration(RestoreStatus.LOCKED, layout);
        }
        HudLayout restored;
        try {
            restored = layout.restoreBinding(id);
        } catch (IllegalArgumentException cycle) {
            return new Restoration(RestoreStatus.CYCLE, layout);
        }
        if (restored == layout) {
            return new Restoration(RestoreStatus.SCALE, layout);
        }
        for (String locked : layout.lockedFollowers()) {
            String parent = layout.rule(locked).parent();
            if (layout.follows(parent, id) && (source(layout, parent) == null
                    || !measured(layout, parent) || !measured(restored, parent))) {
                return new Restoration(RestoreStatus.UNMEASURED, layout);
            }
        }
        HudLayout protectedLayout = protectLocked(layout, restored);
        return new Restoration(protectedLayout == layout ? RestoreStatus.LOCKED : RestoreStatus.READY, protectedLayout);
    }

    public boolean canDetach(HudLayout layout, String id) {
        Link link = layout.rule(id).link();
        return (link == Link.FULL || link == Link.FOLLOW) && !layout.relationLocked(id)
                && independent(layout, id, Anchor.NATIVE) != null;
    }

    private boolean measured(HudLayout layout, String id) {
        while (!id.isEmpty()) {
            HudRule rule = layout.effective(id);
            if (rule.link() == Link.NONE && rule.anchor() == Anchor.NATIVE && (rule.scale() == 1 || HudLayout.isGroup(id))) {
                return true;
            }
            if (rule.link() != Link.FULL && layout.source(id, bounds) == null) {
                return false;
            }
            if (rule.link() == Link.FOLLOW && layout.source(rule.parent(), bounds) == null) {
                return false;
            }
            id = rule.parent();
        }
        return true;
    }

    public HudLayout anchor(HudLayout layout, String id, Anchor anchor) {
        if (layout.relationLocked(id) || layout.rule(id).link() == Link.GROUP) {
            return layout;
        }
        HudRule independent = independent(layout, id, anchor);
        return independent == null ? layout : protectLocked(layout, layout.detach(id, independent));
    }

    HudRule independent(HudLayout layout, String id, Anchor anchor) {
        if (layout.rule(id).link() != Link.NONE && layout.effective(id).link() == Link.NONE && anchor == Anchor.NATIVE) {
            return layout.effective(id);
        }
        if (!measured(layout, id)) {
            return null;
        }
        HudTransform before = transform(layout, id);
        HudRule rule = new HudRule(anchor, 0, 0, before.scale(), Math.max(0.01, layout.opacity(id)), layout.locked(id), Link.NONE, "");
        if (layout.source(id, bounds) == null && (anchor != Anchor.NATIVE || before.scale() != 1)) {
            return null;
        }
        HudTransform after = transform(layout.update(Map.of(id, rule)), id);
        double horizontal = before.offsetX() - after.offsetX();
        double vertical = before.offsetY() - after.offsetY();
        if (Math.abs(horizontal) > HudRule.MAX_OFFSET || Math.abs(vertical) > HudRule.MAX_OFFSET) {
            return null;
        }
        return rule.offset(horizontal, vertical);
    }

    public HudLayout link(HudLayout layout, Collection<String> selection, String parent, Link link) {
        HudBox target = box(layout, parent);
        if (link == Link.GROUP) {
            var members = new LinkedHashSet<>(selection);
            members.add(parent);
            return HudGroups.create(this, layout, members);
        }
        if (target == null || link != Link.FOLLOW && link != Link.FULL || layout.locked(parent)
                || !layout.available(parent) || !measured(layout, parent)) {
            return layout;
        }
        HudTransform reference = layout.screenTransform(parent, bounds, width, height, null);
        Map<String, HudRule> changes = new LinkedHashMap<>();
        for (String id : selection) {
            HudRule previous = layout.rule(id);
            if (id.equals(parent) || layout.relationLocked(id) || previous.link() == link && previous.parent().equals(parent)) {
                continue;
            }
            HudBox before = box(layout, id);
            if (before == null || !layout.available(id) || !measured(layout, id)
                    || previous.link() == Link.GROUP || link == Link.FULL && HudLayout.isGroup(id)) {
                return layout;
            }
            HudTransform current = transform(layout, id);
            double scale = current.scale();
            double horizontal = before.centerX() - target.centerX();
            double vertical = before.centerY() - target.centerY();
            if (link == Link.FULL) {
                // 保存目标逆变换与当前变换的合成，不把动态绘制范围固定在绑定时的中心点。
                scale /= reference.scale();
                horizontal = (current.offsetX() - reference.offsetX()) / reference.scale();
                vertical = (current.offsetY() - reference.offsetY()) / reference.scale();
            }
            if (Math.abs(horizontal) > HudRule.MAX_OFFSET || Math.abs(vertical) > HudRule.MAX_OFFSET) {
                return layout;
            }
            double opacity = link == Link.FOLLOW ? Math.max(0.01, layout.opacity(id)) : previous.opacity();
            changes.put(id, new HudRule(Anchor.NATIVE, 0, 0, scale, opacity, false, link, parent).offset(horizontal, vertical));
        }
        return protectLocked(layout, layout.update(changes));
    }
}
