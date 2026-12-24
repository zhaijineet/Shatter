package net.zhaiji.shardui.client.hud;

import net.zhaiji.shardui.client.hud.HudRule.Anchor;
import net.zhaiji.shardui.client.hud.HudRule.Link;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 在布局变更时合并默认绑定和用户规则，渲染时只查询实际生效的依赖。
 */
final class HudBindings {
    static final int MAX_DEPTH = 32;
    private final Map<String, HudRule> rules;
    private final Set<String> available;
    private final Set<String> groups;
    private final Map<String, HudRule> suspended;
    private final Map<String, List<String>> followers;
    private final Set<String> tracked;
    private final boolean active;

    HudBindings(Map<String, HudRule> rules) {
        this(rules, null);
    }

    HudBindings(Map<String, HudRule> rules, Set<String> available) {
        this.rules = Map.copyOf(rules);
        this.available = available;
        Set<String> groups = new HashSet<>();
        if (available != null) {
            this.rules.forEach((id, rule) -> {
                if (rule.link() == Link.GROUP && available.contains(id)) {
                    groups.add(rule.parent());
                }
            });
        }
        this.groups = Set.copyOf(groups);
        Map<String, HudRule> suspended = new HashMap<>();
        Map<String, List<String>> followers = new HashMap<>();
        Set<String> tracked = new HashSet<>();
        boolean active = false;
        for (var entry : this.rules.entrySet()) {
            String id = entry.getKey();
            HudRule rule = entry.getValue();
            if (rule.link() == Link.GROUP && (HudLayout.isGroup(id) || !HudLayout.isGroup(rule.parent()))) {
                throw new IllegalArgumentException("Invalid HUD group member: " + id);
            }
            if (depth(id) > MAX_DEPTH) {
                throw new IllegalArgumentException("Cyclic or excessively deep HUD dependency: " + id);
            }
            if (rule.link() == Link.FOLLOW || rule.link() == Link.FULL) {
                followers.computeIfAbsent(rule.parent(), ignored -> new ArrayList<>()).add(id);
                if (!available(id) || !available(rule.parent())) {
                    // 暂停无效关系而不覆盖磁盘规则；位置跟随的倍率始终属于自身。
                    rule = HudRule.DEFAULT.scale(rule.link() == Link.FOLLOW ? rule.scale() : 1).opacity(rule.opacity()).locked(rule.locked());
                    suspended.put(id, rule);
                }
            }
            if (!available(id)) {
                continue;
            }
            if (rule.link() == Link.GROUP || rule.link() == Link.FOLLOW) {
                tracked.add(id);
                tracked.add(rule.parent());
            } else if (rule.link() == Link.NONE && (rule.scale() != 1 || rule.anchor() != Anchor.NATIVE)) {
                tracked.add(id);
            }
            active |= rule.link() == Link.GROUP || rule.link() == Link.FOLLOW || rule.anchor() != Anchor.NATIVE
                    || rule.scale() != 1 || rule.opacity() != 1 || rule.offsetX() != 0 || rule.offsetY() != 0;
        }
        followers.replaceAll((id, children) -> children.stream().sorted().toList());
        this.followers = Map.copyOf(followers);
        this.tracked = Set.copyOf(tracked);
        this.suspended = Map.copyOf(suspended);
        this.active = active;
    }

    HudBindings override(Map<String, HudRule> changes) {
        Map<String, HudRule> merged = new HashMap<>(rules);
        merged.putAll(changes);
        return new HudBindings(merged, available);
    }

    boolean available(String id) {
        return available == null || available.contains(id) || groups.contains(id);
    }

    HudRule effective(String id) {
        return suspended.isEmpty() ? rule(id) : suspended.getOrDefault(id, rule(id));
    }

    HudRule rule(String id) {
        return rules.getOrDefault(id, HudRule.DEFAULT);
    }

    Set<String> ids() {
        return rules.keySet();
    }

    boolean active() {
        return active;
    }

    boolean requiresBounds(String id) {
        return tracked.contains(id);
    }

    List<String> followers(String id) {
        return followers.getOrDefault(id, List.of());
    }

    int depth(String id) {
        return depth(rules, id);
    }

    static int depth(Map<String, HudRule> rules, String id) {
        int depth = 0;
        while (!id.isEmpty() && depth <= MAX_DEPTH) {
            id = rules.getOrDefault(id, HudRule.DEFAULT).parent();
            depth++;
        }
        return depth;
    }
}
