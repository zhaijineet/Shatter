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
    public static final HudLayout DEFAULT = new HudLayout(Map.of(), true, Map.of(), Set.of(), Map.of(), Set.of());
    public static final int MAX_GROUP_NAME_LENGTH = 32;
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern INVALID_GROUP_NAME = Pattern.compile("[\\p{Cc}\\p{Cs}\\p{Zl}\\p{Zp}]");
    private static final String GROUP_PREFIX = "shatter:group/";
    private static final String GROUP_NAME_PREFIX = "groupName|";
    private static final String HIDDEN_PREFIX = "hidden|";
    private final Map<String, HudRule> rules;
    private final Map<String, HudRule> defaults;
    private final Map<String, List<String>> groups;
    private final Map<String, String> groupNames;
    private final HudBindings bindings;
    private final Set<String> hidden;
    private final Set<String> detached;
    private final boolean snapping;

    private HudLayout(Map<String, HudRule> rules, boolean snapping, Map<String, HudRule> defaults,
                      Set<String> hidden, Map<String, String> groupNames, Set<String> detached) {
        Map<String, List<String>> groups = new HashMap<>();
        Set<String> overrides = new HashSet<>();
        rules.forEach((id, rule) -> {
            if (rule.link() == Link.GROUP && isGroup(rule.parent())) {
                groups.computeIfAbsent(rule.parent(), ignored -> new ArrayList<>()).add(id);
                if (detached.contains(id)) {
                    overrides.add(id);
                }
            } else if (rule.link() == Link.NONE && !isGroup(id) && (detached.contains(id) || HudRule.initial(id).link() != Link.NONE)) {
                overrides.add(id);
            }
        });
        this.detached = Set.copyOf(overrides);
        groups.replaceAll((id, members) -> members.stream().sorted().toList());
        this.groups = Map.copyOf(groups);
        this.defaults = Map.copyOf(defaults);
        this.rules = Map.copyOf(rules);
        Map<String, String> names = new HashMap<>(groupNames);
        names.keySet().removeIf(id -> !hasGroup(id));
        this.groupNames = Map.copyOf(names);
        this.hidden = Set.copyOf(hidden);
        this.snapping = snapping;
        this.bindings = rules.isEmpty() ? null : HudRule.defaults().override(this.rules);
    }

    private HudBindings bindings() {
        // DEFAULT可能在图层注册之前就被初始化。
        return bindings == null ? HudRule.defaults() : bindings;
    }

    public boolean empty() {
        return rules.isEmpty() && hidden.isEmpty();
    }

    public boolean active() {
        return !hidden.isEmpty() || bindings().active();
    }

    public boolean requiresBounds(String id) {
        return bindings().requiresBounds(id);
    }

    public boolean snapping() {
        return snapping;
    }

    public HudLayout toggleSnap() {
        return new HudLayout(rules, !snapping, defaults, hidden, groupNames, detached);
    }

    public HudRule rule(String id) {
        return bindings().rule(id);
    }

    HudRule effective(String id) {
        return bindings().effective(id);
    }

    boolean available(String id) {
        return bindings().available(id);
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
        return new HudLayout(rules, snapping, defaults, hidden, next, detached);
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

    public List<String> followers(String parent) {
        return bindings().followers(parent);
    }

    public double clampScale(String id, double requested) {
        if (!Double.isFinite(requested)) {
            return rule(id).scale();
        }
        return limitScale(id, parentScale(id), requested);
    }

    private double parentScale(String id) {
        double scale = 1;
        HudRule current = effective(id);
        while (current.sharesAdjustment()) {
            current = effective(current.parent());
            scale *= current.scale();
        }
        return scale;
    }

    double limitScale(String id, double unit, double requested) {
        for (String member : members(id)) {
            requested = limitScale(member, unit * rule(member).scale(), requested);
        }
        for (String follower : followers(id)) {
            HudRule rule = effective(follower);
            if (rule.link() == Link.FULL) {
                requested = limitScale(follower, unit * rule.scale(), requested);
            }
        }
        return Math.clamp(requested, 0.25 / unit, 4.0 / unit);
    }

    public HudLayout restoreBinding(String id) {
        HudRule initial = HudRule.initial(id);
        if (initial.link() == Link.NONE || rule(id).link() == Link.GROUP || locked(id)
                || !available(initial.parent()) || locked(initial.parent())) {
            return this;
        }
        HudLayout restored = update(Map.of(id, initial));
        return restored.acceptsScale(id, restored.parentScale(id) * initial.scale()) ? restored : this;
    }

    private boolean acceptsScale(String id, double scale) {
        // 不能只在绘制时截断倍率，否则下次微调会迫使整个上级跳到边界值。
        if (scale < 0.25 - 1.0E-12 || scale > 4.0 + 1.0E-12) {
            return false;
        }
        for (String follower : followers(id)) {
            HudRule rule = effective(follower);
            if (rule.link() == Link.FULL && !acceptsScale(follower, scale * rule.scale())) {
                return false;
            }
        }
        return true;
    }

    HudLayout addGroup(String group, HudRule placement, HudRule origin, Map<String, HudRule> members) {
        Map<String, HudRule> next = new HashMap<>(rules);
        next.put(group, placement);
        next.putAll(members);
        Map<String, HudRule> originals = new HashMap<>(defaults);
        originals.put(group, origin);
        originals.putAll(members);
        return new HudLayout(next, snapping, originals, hidden, groupNames, detached).mergeLocks();
    }

    HudLayout removeGroup(String group, Map<String, HudRule> independent) {
        Map<String, HudRule> next = new HashMap<>(rules);
        Map<String, HudRule> originals = new HashMap<>(defaults);
        next.remove(group);
        originals.remove(group);
        members(group).forEach(originals::remove);
        Set<String> remaining = new HashSet<>(hidden);
        if (remaining.remove(group)) {
            remaining.addAll(members(group));
        }
        return new HudLayout(next, snapping, originals, remaining, groupNames, detached).update(independent);
    }

    public String root(String id) {
        HudRule rule = effective(id);
        while (rule.sharesAdjustment()) {
            id = rule.parent();
            rule = effective(id);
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
            HudRule rule = effective(id);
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
                : new HudLayout(rules, snapping, defaults, hidden, groupNames, detached);
    }

    public HudLayout toggleLock(String id) {
        String root = root(id);
        HudRule rule = rule(root);
        return update(Map.of(root, rule.locked(!rule.locked())));
    }

    private HudLayout mergeLocks() {
        Map<String, HudRule> changes = new HashMap<>();
        rules.forEach((id, rule) -> {
            if (rule.locked() && effective(id).sharesAdjustment()) {
                String root = root(id);
                changes.put(id, rule.locked(false));
                changes.put(root, rule(root).locked(true));
            }
        });
        return changes.isEmpty() ? this : update(changes);
    }

    List<String> lockedFollowers() {
        return rules.keySet().stream().filter(id -> rule(id).locked() && effective(id).link() == Link.FOLLOW)
                .sorted(Comparator.comparingInt(bindings()::depth)).toList();
    }

    public String adjustmentRoot(String id, List<String> selection) {
        String target = root(id);
        if (selection.size() > 1 && !rule(target).locked()) {
            String parent = effective(target).parent();
            while (!parent.isEmpty()) {
                String candidate = root(parent);
                if (rule(candidate).locked()) {
                    break;
                }
                if (selection.stream().anyMatch(selected -> root(selected).equals(candidate))) {
                    target = candidate;
                }
                parent = effective(candidate).parent();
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
        return update(changes, detached);
    }

    HudLayout detach(String id, HudRule independent) {
        if (rule(id).link() == effective(id).link()) {
            return update(Map.of(id, independent));
        }
        Set<String> overrides = new HashSet<>(detached);
        overrides.add(id);
        return update(Map.of(id, independent), overrides);
    }

    private HudLayout update(Map<String, HudRule> changes, Set<String> detached) {
        if (changes.isEmpty()) {
            return this;
        }
        Map<String, HudRule> next = new HashMap<>(rules);
        changes.forEach((id, rule) -> {
            if (!isGroup(id) && rule.equals(HudRule.initial(id)) && (!detached.contains(id) || rule.link() != Link.NONE)) {
                next.remove(id);
            } else {
                next.put(id, rule);
            }
        });
        if (next.equals(rules)) {
            return this;
        }
        return new HudLayout(next, snapping, defaults, hidden, groupNames, detached).mergeLocks();
    }

    public HudLayout resetSelected(List<String> ids) {
        Set<String> selected = new HashSet<>();
        for (String id : ids) {
            if (!locked(id)) {
                String target = rule(id).link() == Link.GROUP ? rule(id).parent() : id;
                selected.add(target);
                selected.addAll(members(target));
            }
        }
        Map<String, HudRule> changes = new HashMap<>();
        for (String id : selected) {
            if (rules.containsKey(id)) {
                changes.put(id, isGroup(id) ? HudRule.DEFAULT : defaults.getOrDefault(id, HudRule.DEFAULT));
            }
        }
        Set<String> overrides = new HashSet<>(detached);
        overrides.removeIf(id -> selected.contains(id) && rule(id).link() != Link.GROUP);
        HudLayout reset = update(changes, overrides);
        for (String id : changes.keySet()) {
            HudRule initial = original(id);
            if (initial.link() == Link.FULL || initial.link() == Link.FOLLOW) {
                try {
                    reset = reset.restoreBinding(id);
                } catch (IllegalArgumentException ignored) {
                    // 若未选中的目标已反向跟随此元素，仅恢复独立位置和大小。
                }
            }
        }
        // 先按重置后的成员关系限制父级倍率，再处理组内恢复原始比例时可能冲突的约束。
        reset = reset.limitResetScales(changes.keySet(), false).limitResetScales(changes.keySet(), true);
        Set<String> remaining = new HashSet<>(hidden);
        remaining.removeAll(selected);
        Map<String, String> names = new HashMap<>(reset.groupNames);
        names.keySet().removeAll(selected);
        return reset.withHiddenAndNames(remaining, names);
    }

    private HudLayout limitResetScales(Set<String> ids, boolean members) {
        Map<String, HudRule> changes = new HashMap<>();
        for (String id : ids) {
            HudRule rule = rule(id);
            if (rule.link() != Link.FULL && (rule.link() == Link.GROUP) == members) {
                double scale = clampScale(id, rule.scale());
                if (scale != rule.scale()) {
                    changes.put(id, rule.scale(scale));
                }
            }
        }
        return update(changes);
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
        for (String id : rules.keySet()) {
            HudRule initial = HudRule.initial(id);
            if (!retained.contains(id) && !initial.parent().isEmpty() && locked(initial.parent())
                    && (!initial.parent().equals(rule(id).parent()) || initial.link() != rule(id).link())) {
                next.put(id, HudRule.DEFAULT);
            }
        }
        Map<String, HudRule> keptDefaults = new HashMap<>(defaults);
        keptDefaults.keySet().retainAll(retained);
        Set<String> remaining = new HashSet<>(hidden);
        remaining.removeIf(id -> !locked(id));
        Map<String, String> names = new HashMap<>(groupNames);
        names.keySet().removeIf(id -> !locked(id));
        if (next.equals(rules)) {
            return withHiddenAndNames(remaining, names);
        }
        repairBindings(next, keptDefaults);
        return new HudLayout(next, snapping, keptDefaults, remaining, names, detached);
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

    HudTransform screenTransform(String id, Map<String, HudBox> bounds, int width, int height, Map<String, HudTransform> cache) {
        HudTransform transform = transform(id, bounds, width, height, cache);
        if (!isGroup(id)) {
            return transform;
        }
        // 组合的输入坐标以建组时的中心为原点，组外跟随者的输入则是屏幕坐标。
        HudRule origin = original(id);
        return new HudTransform(transform.scale(),
                transform.horizontal(-width * origin.anchor().horizontal - origin.offsetX()),
                transform.vertical(-height * origin.anchor().vertical - origin.offsetY()));
    }

    public HudTransform transform(String id, Map<String, HudBox> bounds, int width, int height) {
        return transform(id, bounds, width, height, null);
    }

    HudTransform transform(String id, Map<String, HudBox> bounds, int width, int height, Map<String, HudTransform> cache) {
        if (cache == null) {
            return calculate(id, bounds, width, height, null);
        }
        HudTransform transform = cache.get(id);
        if (transform == null) {
            transform = calculate(id, bounds, width, height, cache);
            cache.put(id, transform);
        }
        return transform;
    }

    private HudTransform nativeGroup(String id, int width, int height, HudRule rule) {
        HudRule origin = original(id);
        return new HudTransform(rule.scale(), width * origin.anchor().horizontal + origin.offsetX() + rule.offsetX(),
                height * origin.anchor().vertical + origin.offsetY() + rule.offsetY());
    }

    private HudTransform calculate(String id, Map<String, HudBox> bounds, int width, int height, Map<String, HudTransform> cache) {
        HudRule rule = effective(id);
        if (rule.link() == Link.FULL) {
            HudTransform parent = screenTransform(rule.parent(), bounds, width, height, cache);
            if (rule.scale() == 1 && rule.offsetX() == 0 && rule.offsetY() == 0) {
                return parent;
            }
            return new HudTransform(Math.clamp(parent.scale() * rule.scale(), 0.25, 4.0),
                    parent.horizontal(rule.offsetX()), parent.vertical(rule.offsetY()));
        }
        if (isGroup(id) && rule.link() == Link.NONE && rule.anchor() == Anchor.NATIVE) {
            return nativeGroup(id, width, height, rule);
        }
        if (rule.link() == Link.NONE && rule.anchor() == Anchor.NATIVE && rule.scale() == 1) {
            return rule.offsetX() == 0 && rule.offsetY() == 0 ? HudTransform.IDENTITY
                    : new HudTransform(1, rule.offsetX(), rule.offsetY());
        }
        HudBox box = source(id, bounds);
        if (box == null) {
            if (isGroup(id)) {
                return nativeGroup(id, width, height, HudRule.DEFAULT);
            }
            return rule.anchor() == Anchor.NATIVE && rule.link() == Link.NONE
                    ? new HudTransform(rule.scale(), rule.offsetX(), rule.offsetY()) : HudTransform.IDENTITY;
        }
        if (rule.link() == Link.GROUP && isGroup(rule.parent())) {
            HudTransform group = transform(rule.parent(), bounds, width, height, cache);
            double scale = Math.clamp(group.scale() * rule.scale(), 0.25, 4.0);
            return new HudTransform(scale, group.horizontal(rule.offsetX()) - box.centerX() * scale,
                    group.vertical(rule.offsetY()) - box.centerY() * scale);
        }
        if (rule.link() != Link.NONE) {
            HudBox parent = source(rule.parent(), bounds);
            if (parent == null) {
                return isGroup(id) ? nativeGroup(id, width, height, HudRule.DEFAULT) : HudTransform.IDENTITY;
            }
            HudTransform transform = transform(rule.parent(), bounds, width, height, cache);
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

    private String savedLink(String id, HudRule rule) {
        if (!detached.contains(id) || rule.equals(HudRule.DEFAULT)) {
            return rule.link().name();
        }
        return rule.link() == Link.GROUP ? "DETACHED_GROUP" : "DETACHED";
    }

    public List<String> entries() {
        Set<String> saved = new HashSet<>(rules.keySet());
        saved.addAll(hidden);
        List<String> entries = new ArrayList<>();
        for (String id : saved.stream().sorted().toList()) {
            if (!rules.containsKey(id)) {
                // 只改显隐时不把当前模组的默认绑定固化为用户规则。
                entries.add(HIDDEN_PREFIX + id);
                continue;
            }
            HudRule rule = rule(id);
            String entry = String.join("|", id, rule.anchor().name(), Double.toString(rule.offsetX()), Double.toString(rule.offsetY()),
                    Double.toString(rule.scale()), Boolean.toString(rule.locked()),
                    savedLink(id, rule), rule.parent());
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
        Set<String> detached = new HashSet<>();
        Map<String, String> groupNames = new HashMap<>();
        for (String entry : entries) {
            if (entry == null) {
                continue;
            }
            if (entry.startsWith(HIDDEN_PREFIX)) {
                String id = entry.substring(HIDDEN_PREFIX.length());
                if (IDENTIFIER.matcher(id).matches() && !isGroup(id) && !rules.containsKey(id)) {
                    hidden.add(id);
                }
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
                Link link = switch (parts[6]) {
                    case "OVERLAY" -> Link.FULL;
                    case "DETACHED" -> Link.NONE;
                    case "DETACHED_GROUP" -> Link.GROUP;
                    default -> Link.valueOf(parts[6]);
                };
                String parent = parts[7];
                boolean group = isGroup(id);
                boolean member = link == Link.GROUP && isGroup(parent);
                if (link == Link.NONE ? !parent.isEmpty() : !IDENTIFIER.matcher(parent).matches()) {
                    continue;
                }
                if ((group || member) != (fields == 12) || parts[6].equals("DETACHED_GROUP") && !member
                        || group && (!id.matches("shatter:group/[1-9][0-9]*")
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
                if (!group && (rule.equals(HudRule.DEFAULT) || parts[6].equals("DETACHED") || parts[6].equals("DETACHED_GROUP"))) {
                    // 兼容旧版用零偏移NONE记录的明确解绑，之后修改位置或锁定仍保留该选择。
                    detached.add(id);
                }
                rules.put(id, rule);
            } catch (IllegalArgumentException ignored) {
                // 单条手写配置无效时保留其他元素。
            }
        }
        repairBindings(rules, defaults);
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
        rules.entrySet().removeIf(entry -> !isGroup(entry.getKey()) && !detached.contains(entry.getKey())
                && entry.getValue().equals(HudRule.initial(entry.getKey())));
        defaults.keySet().retainAll(rules.keySet());
        hidden.removeIf(id -> isGroup(id) && !rules.containsKey(id));
        return new HudLayout(rules, snapping, defaults, hidden, groupNames, detached).mergeLocks();
    }

    private static void repairBindings(Map<String, HudRule> rules, Map<String, HudRule> defaults) {
        Set<String> sources = new HashSet<>(HudRule.defaults().ids());
        sources.addAll(rules.keySet());
        List<String> path = new ArrayList<>();
        for (String source : sources.stream().sorted().toList()) {
            path.clear();
            String current = source;
            while (!current.isEmpty()) {
                int cycle = path.indexOf(current);
                if (cycle >= 0 || path.size() >= HudBindings.MAX_DEPTH) {
                    // 只在环内断开依赖，并优先保留用户设置，避免牵连正常的下游元素。
                    List<String> invalid = path.subList(Math.max(0, cycle), path.size());
                    String cut = invalid.stream().filter(id -> !rules.containsKey(id)).findFirst().orElse(invalid.getFirst());
                    rules.put(cut, HudRule.DEFAULT);
                    if (!isGroup(cut)) {
                        defaults.remove(cut);
                    }
                    break;
                }
                path.add(current);
                current = rules.getOrDefault(current, HudRule.initial(current)).parent();
            }
        }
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
                && layout.defaults.equals(defaults) && layout.hidden.equals(hidden) && layout.groupNames.equals(groupNames)
                && layout.detached.equals(detached);
    }

    @Override
    public int hashCode() {
        return Objects.hash(rules, defaults, snapping, hidden, groupNames, detached);
    }
}
