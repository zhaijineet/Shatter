package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HudGroups {
    private HudGroups() {}

    static HudLayout create(HudSpace space, HudLayout layout, Collection<String> selection) {
        List<String> members = selection.stream().distinct().toList();
        if (members.size() < 2 || members.stream().anyMatch(id -> HudLayout.isGroup(id) || layout.locked(id) || !layout.available(id)
                || layout.rule(id).sharesAdjustment() || layout.rule(id).link() == Link.FOLLOW && !space.canDetach(layout, id))) {
            return layout;
        }
        return create(space, layout, members, HudRule.DEFAULT);
    }

    private static HudLayout create(HudSpace space, HudLayout layout, List<String> members, HudRule previous) {
        if (!space.bounds().keySet().containsAll(members)) {
            return layout;
        }
        HudBox range = space.union(layout, members);
        String group = layout.nextGroup();
        Anchor nearest = nearest(range.centerX() / space.width(), range.centerY() / space.height());
        HudRule origin = new HudRule(nearest, range.centerX() - space.width() * nearest.horizontal,
                range.centerY() - space.height() * nearest.vertical, 1, false, Link.NONE, "");
        Map<String, HudRule> children = new HashMap<>();
        for (String id : members) {
            HudBox box = space.box(layout, id);
            double horizontal = box.centerX() - range.centerX();
            double vertical = box.centerY() - range.centerY();
            if (Math.abs(horizontal) > HudRule.MAX_OFFSET || Math.abs(vertical) > HudRule.MAX_OFFSET) {
                return layout;
            }
            children.put(id, new HudRule(Anchor.NATIVE, horizontal, vertical, space.transform(layout, id).scale(), false, Link.GROUP, group));
        }
        HudRule placement = HudRule.DEFAULT.locked(previous.locked());
        if (previous.link() == Link.FOLLOW) {
            HudBox parent = space.box(layout, previous.parent());
            if (parent == null) {
                return layout;
            }
            placement = new HudRule(Anchor.NATIVE, range.centerX() - parent.centerX(), range.centerY() - parent.centerY(),
                    1, previous.locked(), Link.FOLLOW, previous.parent());
        } else if (previous.anchor() != Anchor.NATIVE) {
            Anchor anchor = previous.anchor();
            placement = new HudRule(anchor, range.left() - (space.width() - range.width()) * anchor.horizontal,
                    range.top() - (space.height() - range.height()) * anchor.vertical, 1, previous.locked(), Link.NONE, "");
        }
        if (!validOffset(origin) || !validOffset(placement)) {
            return layout;
        }
        return layout.addGroup(group, placement, origin, children);
    }

    private static boolean validOffset(HudRule rule) {
        return Math.abs(rule.offsetX()) <= HudRule.MAX_OFFSET && Math.abs(rule.offsetY()) <= HudRule.MAX_OFFSET;
    }

    private static Anchor nearest(double horizontal, double vertical) {
        double column = Math.round(horizontal * 2) * 0.5;
        double row = Math.round(vertical * 2) * 0.5;
        for (Anchor anchor : Anchor.values()) {
            if (anchor != Anchor.NATIVE && anchor.horizontal == column && anchor.vertical == row) {
                return anchor;
            }
        }
        return Anchor.CENTER;
    }

    /**
     * 在有原始测量数据时把旧主从组合展平，未加载模组的旧规则留待下次编辑。
     */
    public static HudLayout migrate(HudSpace space, HudLayout layout) {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        for (String member : layout.legacyMembers()) {
            String root = layout.root(member);
            if (!HudLayout.isGroup(root)) {
                groups.computeIfAbsent(root, ignored -> new ArrayList<>(List.of(root))).add(member);
            }
        }
        for (var entry : groups.entrySet()) {
            try {
                layout = create(space, layout, entry.getValue(), layout.rule(entry.getKey()));
            } catch (IllegalArgumentException ignored) {
                // 增加组节点后超出关系深度上限，保留旧配置。
            }
        }
        return layout;
    }

    public static HudLayout dissolve(HudSpace space, HudLayout layout, String group) {
        if (layout.locked(group) || layout.members(group).isEmpty()) {
            return layout;
        }
        Map<String, HudRule> detached = new HashMap<>();
        List<String> targets = new ArrayList<>(layout.members(group));
        targets.addAll(layout.followers(group));
        for (String id : targets) {
            if (!layout.available(id) || space.box(layout, id) == null && layout.rule(id).link() == Link.GROUP) {
                return layout;
            }
            HudRule independent = space.independent(layout, id, Anchor.NATIVE);
            if (independent == null) {
                return layout;
            }
            detached.put(id, independent);
        }
        return layout.removeGroup(group, detached);
    }
}
