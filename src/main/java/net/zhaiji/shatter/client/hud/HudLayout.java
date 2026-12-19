package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

public final class HudLayout {
    public static final HudLayout DEFAULT = new HudLayout(Map.of(), true, Map.of(), Set.of(), Map.of());
    public static final int MAX_GROUP_NAME_LENGTH = 32;
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern INVALID_GROUP_NAME = Pattern.compile("[\\p{Cc}\\p{Cs}\\p{Zl}\\p{Zp}]");
    private static final int MAX_DEPTH = 32;
    private static final String GROUP_PREFIX = "shatter:group/";
    private static final String GROUP_NAME_PREFIX = "groupName|";
    private final Map<String, HudRule> rules;
    private final Map<String, HudRule> defaults;
    private final Map<String, List<String>> groups;
    private final Map<String, String> groupNames;
    private final Set<String> tracked;
    private final Set<String> hidden;
    private final boolean snapping;

    private HudLayout(Map<String, HudRule> rules, boolean snapping, Map<String, HudRule> defaults,
                      Set<String> hidden, Map<String, String> groupNames) {
        Map<String, List<String>> groups = new HashMap<>();
        rules.forEach((id, rule) -> {
            if (rule.link() == Link.GROUP && isGroup(rule.parent())) {
                groups.computeIfAbsent(rule.parent(), ignored -> new ArrayList<>()).add(id);
            }
        });
        groups.replaceAll((id, members) -> members.stream().sorted().toList());
        this.groups = Map.copyOf(groups);
        this.defaults = Map.copyOf(defaults);
        this.rules = Map.copyOf(rules);
        Map<String, String> names = new HashMap<>(groupNames);
        names.keySet().removeIf(id -> !hasGroup(id));
        this.groupNames = Map.copyOf(names);
        this.hidden = Set.copyOf(hidden);
        this.snapping = snapping;
        Set<String> tracked = new HashSet<>();
        for (var entry : rules.entrySet()) {
            HudRule rule = entry.getValue();
            if (rule.scale() != 1 || rule.anchor() != Anchor.NATIVE || rule.link() != Link.NONE) {
                tracked.add(entry.getKey());
            }
            if (!rule.parent().isEmpty()) {
                tracked.add(rule.parent());
            }
        }
        this.tracked = Set.copyOf(tracked);
    }

    public boolean empty() {
        return rules.isEmpty() && hidden.isEmpty();
    }

    public boolean requiresBounds(String id) {
        return tracked.contains(id);
    }

    public boolean snapping() {
        return snapping;
    }

    public HudLayout toggleSnap() {
        return new HudLayout(rules, !snapping, defaults, hidden, groupNames);
    }

    public HudRule rule(String id) {
        return rules.getOrDefault(id, HudRule.initial(id));
    }

    public static boolean isGroup(String id) {
        return id.startsWith(GROUP_PREFIX);
    }

    public List<String> members(String group) {
        return groups.getOrDefault(group, List.of());
    }

    private boolean hasGroup(String id) {
        return id != null && rules.containsKey(id) && members(id).size() >= 2;
    }

    public String groupName(String id) {
        return id == null ? "" : groupNames.getOrDefault(id, "");
    }

    public HudLayout renameGroup(String id, String name) {
        if (!hasGroup(id) || name == null) {
            return this;
        }
        String normalized = normalizeGroupName(name);
        if (normalized == null || normalized.equals(groupName(id))) {
            return this;
        }
        Map<String, String> next = new HashMap<>(groupNames);
        if (normalized.isEmpty()) {
            next.remove(id);
        } else {
            next.put(id, normalized);
        }
        return new HudLayout(rules, snapping, defaults, hidden, next);
    }

    private static String normalizeGroupName(String name) {
        String stripped = name.strip();
        if (INVALID_GROUP_NAME.matcher(stripped).find()) {
            return null;
        }
        return stripped.codePointCount(0, stripped.length()) <= MAX_GROUP_NAME_LENGTH ? stripped
                : stripped.substring(0, stripped.offsetByCodePoints(0, MAX_GROUP_NAME_LENGTH)).stripTrailing();
    }

    String nextGroup() {
        int number = 1;
        while (rules.containsKey(GROUP_PREFIX + number)) {
            number++;
        }
        return GROUP_PREFIX + number;
    }

    List<String> legacyMembers() {
        return rules.keySet().stream().filter(id -> rule(id).link() == Link.GROUP && !isGroup(rule(id).parent())).sorted().toList();
    }

    public HudRule original(String id) {
        return defaults.getOrDefault(id, HudRule.initial(id));
    }

    List<String> followers(String parent) {
        return rules.keySet().stream().filter(id -> rule(id).link() == Link.FOLLOW && rule(id).parent().equals(parent)).toList();
    }

    HudLayout addGroup(String group, HudRule placement, HudRule origin, Map<String, HudRule> members) {
        Map<String, HudRule> next = new HashMap<>(rules);
        next.put(group, placement);
        next.putAll(members);
        Map<String, HudRule> originals = new HashMap<>(defaults);
        originals.put(group, origin);
        originals.putAll(members);
        return new HudLayout(next, snapping, originals, hidden, groupNames).validate();
    }

    HudLayout removeGroup(String group, Map<String, HudRule> detached) {
        Map<String, HudRule> next = new HashMap<>(rules);
        Map<String, HudRule> originals = new HashMap<>(defaults);
        next.remove(group);
        originals.remove(group);
        members(group).forEach(originals::remove);
        Set<String> remaining = new HashSet<>(hidden);
        if (remaining.remove(group)) {
            remaining.addAll(members(group));
        }
        return new HudLayout(next, snapping, originals, remaining, groupNames).update(detached);
    }

    public String root(String id) {
        HudRule rule = rule(id);
        while (rule.sharesAdjustment()) {
            id = rule.parent();
            rule = rule(id);
        }
        return id;
    }

    public boolean locked(String id) {
        return rule(root(id)).locked();
    }

    public boolean explicitlyHidden(String id) {
        return hidden.contains(id);
    }

    public boolean hidden(String id) {
        if (hidden.isEmpty()) {
            return false;
        }
        while (!hidden.contains(id)) {
            HudRule rule = rule(id);
            if (!rule.sharesAdjustment()) {
                return false;
            }
            id = rule.parent();
        }
        return true;
    }

    public HudLayout toggleHidden(Collection<String> ids) {
        Set<String> next = new HashSet<>(hidden);
        if (next.containsAll(ids)) {
            next.removeAll(ids);
        } else {
            next.addAll(ids);
        }
        return withHiddenAndNames(next, groupNames);
    }

    private HudLayout withHiddenAndNames(Set<String> hidden, Map<String, String> groupNames) {
        return this.hidden.equals(hidden) && this.groupNames.equals(groupNames) ? this
                : new HudLayout(rules, snapping, defaults, hidden, groupNames);
    }

    public HudLayout toggleLock(String id) {
        String root = root(id);
        HudRule rule = rule(root);
        return update(Map.of(root, rule.locked(!rule.locked())));
    }

    private HudLayout mergeLocks() {
        Map<String, HudRule> changes = new HashMap<>();
        rules.forEach((id, rule) -> {
            if (rule.locked() && rule.sharesAdjustment()) {
                String root = root(id);
                changes.put(id, rule.locked(false));
                changes.put(root, rule(root).locked(true));
            }
        });
        return changes.isEmpty() ? this : update(changes);
    }

    List<String> lockedFollowers() {
        return rules.keySet().stream().filter(id -> rule(id).locked() && rule(id).link() == Link.FOLLOW)
                .sorted(Comparator.comparingInt(this::depth)).toList();
    }

    private int depth(String id) {
        int depth = 0;
        while (!id.isEmpty() && depth <= MAX_DEPTH) {
            id = rule(id).parent();
            depth++;
        }
        return depth;
    }

    public String adjustmentRoot(String id, List<String> selection) {
        String target = root(id);
        if (selection.size() > 1 && !rule(target).locked()) {
            String parent = rule(target).parent();
            while (!parent.isEmpty()) {
                String candidate = root(parent);
                if (rule(candidate).locked()) {
                    break;
                }
                if (selection.stream().anyMatch(selected -> root(selected).equals(candidate))) {
                    target = candidate;
                }
                parent = rule(candidate).parent();
            }
        }
        return target;
    }

    public boolean follows(String id, String parent) {
        while (!id.isEmpty()) {
            if (id.equals(parent)) {
                return true;
            }
            id = rule(id).parent();
        }
        return false;
    }

    public HudLayout update(Map<String, HudRule> changes) {
        Map<String, HudRule> next = new HashMap<>(rules);
        changes.forEach((id, rule) -> {
            if (!isGroup(id) && rule.equals(HudRule.initial(id))) {
                next.remove(id);
            } else {
                next.put(id, rule);
            }
        });
        if (next.equals(rules)) {
            return this;
        }
        return new HudLayout(next, snapping, defaults, hidden, groupNames).validate();
    }

    private HudLayout validate() {
        for (String id : rules.keySet()) {
            if (depth(id) > MAX_DEPTH) {
                throw new IllegalArgumentException("Cyclic or excessively deep HUD dependency: " + id);
            }
        }
        return mergeLocks();
    }

    public HudLayout resetSelected(List<String> ids) {
        Set<String> roots = new HashSet<>();
        for (String id : ids) {
            if (!locked(id)) {
                roots.add(root(id));
            }
        }
        Map<String, HudRule> changes = new HashMap<>();
        for (String id : rules.keySet()) {
            if (roots.contains(root(id))) {
                changes.put(id, isGroup(id) ? HudRule.DEFAULT : defaults.getOrDefault(id, HudRule.DEFAULT));
            }
        }
        HudLayout reset = update(changes);
        for (String id : changes.keySet()) {
            HudRule initial = original(id);
            if (initial.link() == Link.OVERLAY) {
                try {
                    reset = reset.update(Map.of(id, initial));
                } catch (IllegalArgumentException ignored) {
                    // 原版层可能反向跟随AppleSkin，此时仅恢复独立层的默认位置和大小。
                }
            }
        }
        Set<String> remaining = new HashSet<>(hidden);
        remaining.removeIf(id -> roots.contains(root(id)));
        Map<String, String> names = new HashMap<>(reset.groupNames);
        names.keySet().removeAll(roots);
        return reset.withHiddenAndNames(remaining, names);
    }

    public HudLayout resetAll() {
        return snapping ? DEFAULT : DEFAULT.toggleSnap();
    }

    public HudLayout resetUnlocked() {
        Set<String> retained = new HashSet<>();
        for (String id : rules.keySet()) {
            if (locked(id)) {
                while (!id.isEmpty() && retained.add(id)) {
                    retained.addAll(members(id));
                    id = rule(id).parent();
                }
            }
        }
        Map<String, HudRule> next = new HashMap<>(rules);
        next.keySet().retainAll(retained);
        Map<String, HudRule> keptDefaults = new HashMap<>(defaults);
        keptDefaults.keySet().retainAll(retained);
        Set<String> remaining = new HashSet<>(hidden);
        remaining.removeIf(id -> !locked(id));
        Map<String, String> names = new HashMap<>(groupNames);
        names.keySet().removeIf(id -> !locked(id));
        return next.equals(rules) ? withHiddenAndNames(remaining, names) : new HudLayout(next, snapping, keptDefaults, remaining, names);
    }

    HudBox source(String id, Map<String, HudBox> bounds) {
        if (!isGroup(id)) {
            return bounds.get(id);
        }
        HudBox range = null;
        for (String member : members(id)) {
            HudBox box = bounds.get(member);
            if (box != null) {
                HudRule rule = rule(member);
                double halfWidth = box.width() * rule.scale() / 2;
                double halfHeight = box.height() * rule.scale() / 2;
                HudBox local = new HudBox(rule.offsetX() - halfWidth, rule.offsetY() - halfHeight,
                        rule.offsetX() + halfWidth, rule.offsetY() + halfHeight);
                range = range == null ? local : range.union(local);
            }
        }
        return range;
    }

    public HudTransform transform(String id, Map<String, HudBox> bounds, int width, int height) {
        HudRule rule = rule(id);
        if (rule.link() == Link.OVERLAY) {
            return transform(rule.parent(), bounds, width, height);
        }
        if (isGroup(id) && rule.link() == Link.NONE && rule.anchor() == Anchor.NATIVE) {
            HudRule origin = original(id);
            return new HudTransform(rule.scale(), width * origin.anchor().horizontal + origin.offsetX() + rule.offsetX(),
                    height * origin.anchor().vertical + origin.offsetY() + rule.offsetY());
        }
        if (rule.link() == Link.NONE && rule.anchor() == Anchor.NATIVE && rule.scale() == 1) {
            return rule.offsetX() == 0 && rule.offsetY() == 0 ? HudTransform.IDENTITY
                    : new HudTransform(1, rule.offsetX(), rule.offsetY());
        }
        HudBox box = source(id, bounds);
        if (box == null) {
            return rule.anchor() == Anchor.NATIVE && rule.link() == Link.NONE
                    ? new HudTransform(rule.scale(), rule.offsetX(), rule.offsetY()) : HudTransform.IDENTITY;
        }
        if (rule.link() == Link.GROUP && isGroup(rule.parent())) {
            HudTransform group = transform(rule.parent(), bounds, width, height);
            double scale = Math.clamp(group.scale() * rule.scale(), 0.25, 4.0);
            return new HudTransform(scale, group.horizontal(rule.offsetX()) - box.centerX() * scale,
                    group.vertical(rule.offsetY()) - box.centerY() * scale);
        }
        if (rule.link() != Link.NONE) {
            HudBox parent = source(rule.parent(), bounds);
            if (parent == null) {
                return HudTransform.IDENTITY;
            }
            HudTransform transform = transform(rule.parent(), bounds, width, height);
            double factor = rule.link() == Link.GROUP ? transform.scale() : 1;
            double scale = Math.clamp(rule.scale() * factor, 0.25, 4.0);
            return new HudTransform(scale,
                    transform.horizontal(parent.centerX()) + rule.offsetX() * factor - box.centerX() * scale,
                    transform.vertical(parent.centerY()) + rule.offsetY() * factor - box.centerY() * scale);
        }
        Anchor anchor = rule.anchor();
        if (anchor == Anchor.NATIVE) {
            // 保持靠近屏幕边缘的元素向内缩放，不把快捷栏放大到屏幕外。
            boolean chat = id.equals("minecraft:chat");
            double pivotX = chat || box.left() <= 8 ? box.left() : box.right() >= width - 8 ? box.right() : box.centerX();
            double pivotY = !chat && box.top() <= 8 ? box.top() : chat || box.bottom() >= height - 8 ? box.bottom() : box.centerY();
            return new HudTransform(rule.scale(), rule.offsetX() + pivotX * (1 - rule.scale()),
                    rule.offsetY() + pivotY * (1 - rule.scale()));
        }
        return new HudTransform(rule.scale(),
                width * anchor.horizontal + rule.offsetX() - (box.left() + box.width() * anchor.horizontal) * rule.scale(),
                height * anchor.vertical + rule.offsetY() - (box.top() + box.height() * anchor.vertical) * rule.scale());
    }

    public List<String> entries() {
        Set<String> saved = new HashSet<>(rules.keySet());
        saved.addAll(hidden);
        List<String> entries = new ArrayList<>();
        for (String id : saved.stream().sorted().toList()) {
            HudRule rule = rule(id);
            String entry = String.join("|", id, rule.anchor().name(), Double.toString(rule.offsetX()), Double.toString(rule.offsetY()),
                    Double.toString(rule.scale()), Boolean.toString(rule.locked()), rule.link().name(), rule.parent());
            HudRule original = defaults.get(id);
            if (original != null) {
                entry = String.join("|", entry, original.anchor().name(), Double.toString(original.offsetX()),
                        Double.toString(original.offsetY()), Double.toString(original.scale()));
            }
            entries.add(hidden.contains(id) ? entry + "|hidden" : entry);
            if (groupNames.containsKey(id)) {
                entries.add(GROUP_NAME_PREFIX + id + "|" + groupName(id));
            }
        }
        return List.copyOf(entries);
    }

    public static HudLayout read(List<? extends String> entries, boolean snapping) {
        Map<String, HudRule> rules = new HashMap<>();
        Map<String, HudRule> defaults = new HashMap<>();
        Set<String> hidden = new HashSet<>();
        Map<String, String> groupNames = new HashMap<>();
        for (String entry : entries) {
            if (entry == null) {
                continue;
            }
            if (entry.startsWith(GROUP_NAME_PREFIX)) {
                String[] parts = entry.split("\\|", 3);
                if (parts.length == 3 && isGroup(parts[1])) {
                    String name = normalizeGroupName(parts[2]);
                    if (name != null && !name.isEmpty()) {
                        groupNames.putIfAbsent(parts[1], name);
                    }
                }
                continue;
            }
            String[] parts = entry.split("\\|", -1);
            String id = parts[0];
            boolean hide = (parts.length == 9 || parts.length == 13) && parts[parts.length - 1].equals("hidden");
            int fields = hide ? parts.length - 1 : parts.length;
            if (fields != 8 && fields != 12 || !IDENTIFIER.matcher(id).matches() || rules.containsKey(id) || hidden.contains(id)) {
                continue;
            }
            try {
                Link link = Link.valueOf(parts[6]);
                String parent = parts[7];
                boolean group = isGroup(id);
                boolean member = link == Link.GROUP && isGroup(parent);
                if (link == Link.NONE ? !parent.isEmpty() : !IDENTIFIER.matcher(parent).matches()) {
                    continue;
                }
                if ((group || member) != (fields == 12) || group && (!id.matches("shatter:group/[1-9][0-9]*")
                        || link != Link.NONE && link != Link.FOLLOW) || !(parts[5].equals("true") || parts[5].equals("false"))) {
                    continue;
                }
                HudRule rule = parseRule(parts, 1, Boolean.parseBoolean(parts[5]), link, parent);
                if (group || member) {
                    HudRule original = parseRule(parts, 8, false, member ? Link.GROUP : Link.NONE, member ? parent : "");
                    defaults.put(id, original);
                }
                if (hide) {
                    hidden.add(id);
                }
                if (group || !rule.equals(HudRule.initial(id))) {
                    rules.put(id, rule);
                }
            } catch (IllegalArgumentException ignored) {
                // 单条手写配置无效时保留其他元素。
            }
        }
        for (String id : List.copyOf(rules.keySet())) {
            String current = id;
            for (int depth = 0; !current.isEmpty(); depth++) {
                if (depth >= MAX_DEPTH) {
                    rules.put(id, HudRule.DEFAULT);
                    if (!isGroup(id)) {
                        defaults.remove(id);
                    }
                    break;
                }
                current = rules.getOrDefault(current, HudRule.initial(current)).parent();
            }
        }
        Map<String, Integer> counts = new HashMap<>();
        for (HudRule rule : rules.values()) {
            if (rule.link() == Link.GROUP) {
                counts.merge(rule.parent(), 1, Integer::sum);
            }
        }
        rules.keySet().removeIf(id -> isGroup(id) && counts.getOrDefault(id, 0) < 2);
        for (var entry : rules.entrySet()) {
            String parent = entry.getValue().parent();
            if (isGroup(parent) && !rules.containsKey(parent)) {
                // 缺失组节点时断开引用，不能隐式恢复反向覆盖关系形成循环。
                entry.setValue(HudRule.DEFAULT);
                if (!isGroup(entry.getKey())) {
                    defaults.remove(entry.getKey());
                }
            }
        }
        rules.entrySet().removeIf(entry -> !isGroup(entry.getKey()) && entry.getValue().equals(HudRule.initial(entry.getKey())));
        defaults.keySet().retainAll(rules.keySet());
        hidden.removeIf(id -> isGroup(id) && !rules.containsKey(id));
        return new HudLayout(rules, snapping, defaults, hidden, groupNames).mergeLocks();
    }

    private static HudRule parseRule(String[] parts, int start, boolean locked, Link link, String parent) {
        Anchor anchor = Anchor.valueOf(parts[start]);
        double horizontal = Double.parseDouble(parts[start + 1]);
        double vertical = Double.parseDouble(parts[start + 2]);
        double scale = Double.parseDouble(parts[start + 3]);
        HudRule rule = new HudRule(anchor, horizontal, vertical, scale, locked, link, parent);
        if (!(Math.abs(horizontal) <= HudRule.MAX_OFFSET && Math.abs(vertical) <= HudRule.MAX_OFFSET)
                || !Double.isFinite(scale) || !rule.scale(scale).equals(rule)) {
            throw new IllegalArgumentException("Invalid HUD transform");
        }
        return rule;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof HudLayout layout && layout.snapping == snapping && layout.rules.equals(rules)
                && layout.defaults.equals(defaults) && layout.hidden.equals(hidden) && layout.groupNames.equals(groupNames);
    }

    @Override
    public int hashCode() {
        return Objects.hash(rules, defaults, snapping, hidden, groupNames);
    }
}
