package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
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
            children.put(id, new HudRule(Anchor.NATIVE, horizontal, vertical, space.transform(layout, id).scale(), layout.opacity(id), false, Link.GROUP, group));
        }
        if (Math.abs(origin.offsetX()) > HudRule.MAX_OFFSET || Math.abs(origin.offsetY()) > HudRule.MAX_OFFSET) {
            return layout;
        }
        return layout.addGroup(group, HudRule.DEFAULT, origin, children);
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

    public static boolean hasLockedFollower(HudLayout layout, String group) {
        return layout.followers(group).stream().anyMatch(layout::locked);
    }

    public static HudLayout dissolve(HudSpace space, HudLayout layout, String group) {
        if (layout.locked(group) || layout.members(group).isEmpty() || hasLockedFollower(layout, group)) {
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
