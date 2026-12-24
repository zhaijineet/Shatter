package net.zhaiji.shardui.client.hud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.zhaiji.shardui.client.hud.HudRule.Anchor;
import net.zhaiji.shardui.client.hud.HudRule.Link;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 预设和分享共用的布局格式，只保存用户设置，不固化当前加载的模组默认关系。
 */
public final class HudLayoutJson {
    private static final int MAX_ELEMENTS = 4096;
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern GROUP = Pattern.compile(HudLayout.GROUP_PREFIX + "[1-9][0-9]*");
    private static final Set<String> ELEMENT_FIELDS = Set.of("id", "hidden", "detached", "rule", "original", "name");
    private static final Set<String> RULE_FIELDS = Set.of("anchor", "offsetX", "offsetY", "scale", "opacity", "locked", "link", "parent");
    private static final Set<String> TRANSFORM_FIELDS = Set.of("anchor", "offsetX", "offsetY", "scale", "opacity");

    private HudLayoutJson() {}

    public static JsonObject write(HudLayout layout) {
        JsonObject object = new JsonObject();
        object.addProperty("snapping", layout.snapping());
        JsonArray elements = new JsonArray();
        Set<String> saved = layout.savedIds();
        require(saved.size() <= MAX_ELEMENTS, "elements");
        for (String id : saved.stream().sorted().toList()) {
            JsonObject element = new JsonObject();
            element.addProperty("id", id);
            element.addProperty("hidden", layout.explicitlyHidden(id));
            HudRule rule = layout.savedRule(id);
            if (rule != null) {
                JsonObject current = transform(rule);
                current.addProperty("locked", rule.locked());
                current.addProperty("link", rule.link().name());
                if (rule.link() != Link.NONE) {
                    current.addProperty("parent", rule.parent());
                }
                element.add("rule", current);
                if (layout.detached(id)) {
                    element.addProperty("detached", true);
                }
                if (HudLayout.isGroup(id) || rule.link() == Link.GROUP) {
                    element.add("original", transform(layout.original(id)));
                }
                if (!layout.groupName(id).isEmpty()) {
                    element.addProperty("name", layout.groupName(id));
                }
            }
            validate(layout, id);
            elements.add(element);
        }
        object.add("elements", elements);
        return object;
    }

    private static JsonObject transform(HudRule rule) {
        JsonObject object = new JsonObject();
        object.addProperty("anchor", rule.anchor().name());
        object.addProperty("offsetX", rule.offsetX());
        object.addProperty("offsetY", rule.offsetY());
        object.addProperty("scale", rule.scale());
        object.addProperty("opacity", rule.opacity());
        return object;
    }

    public static HudLayout read(JsonObject object) {
        require(object != null && object.size() == 2 && object.get("elements") instanceof JsonArray, "layout");
        boolean snapping = flag(object, "snapping");
        JsonArray elements = object.getAsJsonArray("elements");
        require(elements.size() <= MAX_ELEMENTS, "elements");
        Data data = new Data();
        Set<String> seen = new HashSet<>();
        for (JsonElement value : elements) {
            JsonObject element = object(value, ELEMENT_FIELDS);
            String id = string(element, "id");
            require(identifier(id) && seen.add(id), "id");
            boolean group = HudLayout.isGroup(id);
            boolean hidden = flag(element, "hidden");
            if (hidden) {
                data.hidden.add(id);
            }
            if (!element.has("rule")) {
                require(!group && hidden && element.size() == 2, id);
                continue;
            }
            JsonObject current = object(element.get("rule"), RULE_FIELDS);
            Link link = Link.valueOf(string(current, "link"));
            require(current.has("parent") == (link != Link.NONE), id);
            String parent = link == Link.NONE ? "" : string(current, "parent");
            HudRule rule = transform(current, flag(current, "locked"), link, parent);
            data.rules.put(id, rule);
            boolean member = link == Link.GROUP;
            if (element.has("detached")) {
                require(flag(element, "detached") && !group && (link == Link.NONE || member), id);
                data.detached.add(id);
            }
            require(element.has("original") == (group || member), id);
            if (group || member) {
                JsonObject original = object(element.get("original"), TRANSFORM_FIELDS);
                data.originals.put(id, transform(original, false, member ? Link.GROUP : Link.NONE, member ? parent : ""));
            }
            if (element.has("name")) {
                String name = string(element, "name");
                require(group && !name.isEmpty() && name.equals(HudLayout.normalizeGroupName(name)), id);
                data.names.put(id, name);
            }
        }
        return data.build(snapping);
    }

    private static HudRule transform(JsonObject object, boolean locked, Link link, String parent) {
        return new HudRule(Anchor.valueOf(string(object, "anchor")), number(object, "offsetX"), number(object, "offsetY"),
                number(object, "scale"), number(object, "opacity"), locked, link, parent);
    }

    private static void validate(HudLayout layout, String id) {
        require(identifier(id), "id");
        HudRule rule = layout.savedRule(id);
        boolean group = HudLayout.isGroup(id);
        if (rule == null) {
            require(!group && layout.explicitlyHidden(id), id);
            return;
        }
        String parent = rule.parent();
        require(rule.link() == Link.NONE ? parent.isEmpty() : identifier(parent) && rule.anchor() == Anchor.NATIVE, id);
        require(!HudLayout.isGroup(parent) || layout.members(parent).size() >= 2 && layout.savedRule(parent) != null, id);
        require(validTransform(rule) && (group || !rule.equals(HudRule.DEFAULT) || layout.detached(id)), id);
        if (group) {
            require(layout.members(id).size() >= 2 && (rule.link() == Link.NONE || rule.link() == Link.FOLLOW), id);
            HudRule original = layout.original(id);
            require(validTransform(original) && original.anchor() != Anchor.NATIVE && original.scale() == 1, id);
        } else if (rule.link() == Link.GROUP) {
            HudRule original = layout.original(id);
            require(!rule.locked() && HudLayout.isGroup(parent) && validTransform(original) && original.anchor() == Anchor.NATIVE
                    && original.scale() >= 0.25 && original.scale() <= 4, id);
        }
        if (rule.sharesAdjustment()) {
            double scale = combinedScale(layout, rule);
            require(scale >= 0.25 - 1.0E-12 && scale <= 4.0 + 1.0E-12, id);
        }
    }

    private static double combinedScale(HudLayout layout, HudRule rule) {
        double scale = rule.scale();
        while (rule.sharesAdjustment()) {
            rule = layout.rule(rule.parent());
            scale *= rule.scale();
        }
        return scale;
    }

    private static boolean validTransform(HudRule rule) {
        return Math.abs(rule.offsetX()) <= HudRule.MAX_OFFSET && Math.abs(rule.offsetY()) <= HudRule.MAX_OFFSET
                && rule.opacity() >= 0.01 && rule.opacity() <= 1
                && Double.isFinite(rule.scale()) && rule.scale(rule.scale()).equals(rule);
    }

    private static boolean identifier(String id) {
        return id.length() <= 256 && (HudLayout.isGroup(id) ? GROUP : IDENTIFIER).matcher(id).matches();
    }

    private static JsonObject object(JsonElement value, Set<String> fields) {
        require(value instanceof JsonObject && fields.containsAll(value.getAsJsonObject().keySet()), "object");
        return value.getAsJsonObject();
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        require(value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString(), key);
        return value.getAsString();
    }

    private static boolean flag(JsonObject object, String key) {
        JsonElement value = object.get(key);
        require(value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean(), key);
        return value.getAsBoolean();
    }

    private static double number(JsonObject object, String key) {
        JsonElement value = object.get(key);
        require(value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(), key);
        return value.getAsDouble();
    }

    private static void require(boolean valid, String field) {
        if (!valid) {
            throw new IllegalArgumentException("Invalid HUD layout: " + field);
        }
    }

    public static Set<String> explicitIds(HudLayout layout) {
        Set<String> ids = layout.savedIds();
        ids.removeIf(HudLayout::isGroup);
        return Set.copyOf(ids);
    }

    public static Set<String> ids(HudLayout layout) {
        Set<String> ids = new HashSet<>();
        for (String id : layout.savedIds()) {
            if (!HudLayout.isGroup(id)) {
                ids.add(id);
            }
            HudRule rule = layout.savedRule(id);
            if (rule != null && !rule.parent().isEmpty() && !HudLayout.isGroup(rule.parent())) {
                ids.add(rule.parent());
            }
        }
        return Set.copyOf(ids);
    }

    /**
     * 选取导出项，缺少任意组员或跟随目标时拒绝导出。
     */
    public static HudLayout select(HudLayout layout, Set<String> ids) {
        Data data = new Data();
        data.copy(layout, ids, true);
        return data.build(layout.snapping());
    }

    /**
     * 清理缺失项，无法保留的关系按目标缺席时的独立状态解除。
     */
    public static HudLayout retain(HudLayout layout, Set<String> ids) {
        Data data = new Data();
        data.copy(layout, ids, false);
        return data.build(layout.snapping());
    }

    /**
     * 仅覆盖导入布局显式设置的元素，保留当前吸附选项和对仍存在目标的引用。
     */
    public static HudLayout merge(HudLayout base, HudLayout incoming) {
        Data data = new Data();
        Set<String> replaced = explicitIds(incoming);
        Set<String> saved = base.savedIds();
        Set<String> imported = incoming.savedIds();
        Map<String, String> renamed = new HashMap<>();
        int number = 1;
        for (String id : imported.stream().filter(HudLayout::isGroup).sorted().toList()) {
            if (saved.contains(id)) {
                while (saved.contains(HudLayout.GROUP_PREFIX + number) || imported.contains(HudLayout.GROUP_PREFIX + number)) {
                    number++;
                }
                renamed.put(id, HudLayout.GROUP_PREFIX + number++);
            }
        }
        Set<String> retained = new HashSet<>(ids(base));
        retained.removeAll(replaced);
        data.copy(base, retained, false, replaced);
        for (String id : imported) {
            data.put(incoming, id, renamed);
        }
        return data.build(base.snapping());
    }

    private static final class Data {
        private final Map<String, HudRule> rules = new HashMap<>();
        private final Map<String, HudRule> originals = new HashMap<>();
        private final Map<String, String> names = new HashMap<>();
        private final Set<String> hidden = new HashSet<>();
        private final Set<String> detached = new HashSet<>();

        private HudLayout build(boolean snapping) {
            HudLayout layout = new HudLayout(rules, snapping, originals, hidden, names, detached);
            Set<String> saved = layout.savedIds();
            require(saved.size() <= MAX_ELEMENTS, "elements");
            saved.forEach(id -> validate(layout, id));
            return layout.mergeLocks();
        }

        private void copy(HudLayout layout, Set<String> ids, boolean strict) {
            copy(layout, ids, strict, Set.of());
        }

        private void copy(HudLayout layout, Set<String> ids, boolean strict, Set<String> replaced) {
            Set<String> saved = layout.savedIds();
            Set<String> retained = new HashSet<>(ids);
            retained.removeIf(HudLayout::isGroup);
            for (String group : saved) {
                if (HudLayout.isGroup(group)) {
                    long count = layout.members(group).stream().filter(ids::contains).count();
                    require(!strict || count == 0 || count == layout.members(group).size(), group);
                    if (count >= 2) {
                        retained.add(group);
                    }
                }
            }
            saved.retainAll(retained);
            retained.addAll(replaced);
            for (String id : saved) {
                HudRule rule = layout.savedRule(id);
                if (rule == null || rule.link() == Link.NONE || retained.contains(rule.parent())) {
                    put(layout, id, Map.of());
                    continue;
                }
                require(!strict, rule.parent());
                if (layout.explicitlyHidden(id) || rule.link() == Link.GROUP && layout.explicitlyHidden(rule.parent())) {
                    hidden.add(id);
                }
                if (HudLayout.isGroup(id)) {
                    originals.put(id, layout.original(id));
                    if (!layout.groupName(id).isEmpty()) {
                        names.put(id, layout.groupName(id));
                    }
                } else if (layout.detached(id) || rule.link() != Link.GROUP || HudRule.initial(id).link() != Link.NONE) {
                    detached.add(id);
                }
                // 仍在跟随该元素的下级保存的是相对倍率，直接置为1可能导致下级越界。
                boolean parent = layout.followers(id).stream().anyMatch(child -> saved.contains(child) && layout.rule(child).link() == Link.FULL);
                double scale = rule.link() == Link.FULL && !parent ? 1 : combinedScale(layout, rule);
                HudRule independent = HudRule.DEFAULT.scale(scale).opacity(layout.opacity(id)).locked(rule.locked() || rule.link() == Link.GROUP && layout.locked(rule.parent()));
                if (HudLayout.isGroup(id) || detached.contains(id) || !independent.equals(HudRule.DEFAULT)) {
                    rules.put(id, independent);
                }
            }
        }

        private void put(HudLayout layout, String source, Map<String, String> renamed) {
            String id = renamed.getOrDefault(source, source);
            if (layout.explicitlyHidden(source)) {
                hidden.add(id);
            }
            HudRule rule = layout.savedRule(source);
            if (rule == null) {
                return;
            }
            rules.put(id, remap(rule, renamed));
            if (layout.detached(source)) {
                detached.add(id);
            }
            if (HudLayout.isGroup(id) || rule.link() == Link.GROUP) {
                originals.put(id, remap(layout.original(source), renamed));
            }
            if (!layout.groupName(source).isEmpty()) {
                names.put(id, layout.groupName(source));
            }
        }

        private static HudRule remap(HudRule rule, Map<String, String> renamed) {
            String parent = renamed.get(rule.parent());
            return parent == null ? rule : new HudRule(rule.anchor(), rule.offsetX(), rule.offsetY(), rule.scale(), rule.opacity(),
                    rule.locked(), rule.link(), parent);
        }
    }
}
