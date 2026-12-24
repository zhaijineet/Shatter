package net.zhaiji.shatter.client.hud;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.zhaiji.shatter.client.hud.HudRule.Link;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

final class HudLayoutJsonTests {
    private static final String HEALTH = "minecraft:health";
    private static final String FOOD = "minecraft:food";
    private static final String ENERGY = "test:energy";
    private static final String METER = "test:meter";
    private static final String LABEL = "test:label";
    private static final HudSpace SPACE = new HudSpace(Map.of(
            HEALTH, new HudBox(20, 160, 100, 180), FOOD, new HudBox(120, 160, 200, 180),
            ENERGY, new HudBox(10, 10, 50, 30), METER, new HudBox(55, 10, 95, 30),
            LABEL, new HudBox(100, 10, 160, 30)), 320, 240);

    private HudLayoutJsonTests() {}

    static HudLayout roundTrip(HudLayout layout) {
        String text = HudLayoutJson.write(layout).toString();
        return HudLayoutJson.read(JsonParser.parseString(text).getAsJsonObject());
    }

    static void run() {
        check(roundTrip(HudLayout.DEFAULT).equals(HudLayout.DEFAULT));
        invalidInputs();
        merge();
        selection();
        opacity();
        System.out.println("Shatter: HUD JSON validation, selection, missing elements and group remapping passed");
    }

    private static void opacity() {
        HudLayout layout = HudLayout.DEFAULT.update(Map.of(FOOD, HudRule.DEFAULT.opacity(0.8)));
        check(layout.active() && !layout.requiresBounds(FOOD) && layout.equals(roundTrip(layout)));
        check(HudRule.DEFAULT.opacity(0).opacity() == 0.01 && HudRule.DEFAULT.opacity(2).opacity() == 1);
        check(HudRule.DEFAULT.opacity(Double.NaN).equals(HudRule.DEFAULT));
        HudLayout grouped = SPACE.link(layout, List.of(HEALTH), FOOD, Link.GROUP);
        String group = grouped.root(FOOD);
        grouped = grouped.update(Map.of(group, grouped.rule(group).opacity(0.5)));
        check(grouped.opacity(HEALTH) == 0.5 && grouped.opacity(FOOD) == 0.4);
        HudLayout linked = SPACE.link(grouped, List.of(LABEL), FOOD, Link.FULL);
        linked = SPACE.link(linked, List.of(METER), LABEL, Link.FULL);
        linked = SPACE.link(linked, List.of(ENERGY), LABEL, Link.FOLLOW);
        check(linked.opacity(ENERGY) == 1 && linked.opacity(LABEL) == 0.4 && linked.opacity(METER) == 0.4);
        check(linked.equals(roundTrip(linked)) && linked.toggleHidden(List.of(group)).opacity(METER) == 0.4);
        HudLayout positionOnly = SPACE.link(linked, List.of(LABEL), FOOD, Link.FOLLOW);
        check(positionOnly.opacity(LABEL) == 0.4 && positionOnly.opacity(METER) == 0.4);
        positionOnly = positionOnly.update(Map.of(group, grouped.rule(group).opacity(1)));
        check(positionOnly.opacity(FOOD) == 0.8 && roundTrip(positionOnly).opacity(METER) == 0.4);
        HudLayout separate = HudGroups.dissolve(SPACE, grouped, group);
        check(separate.opacity(FOOD) == 0.4 && separate.opacity(HEALTH) == 0.5);
        check(grouped.update(Map.of(group, grouped.rule(group).opacity(1))).opacity(FOOD) == 0.8);
        check(SPACE.position(layout, FOOD, HudRule.Anchor.TOP).opacity(FOOD) == 0.8);
        check(layout.toggleLock(FOOD).resetUnlocked().opacity(FOOD) == 0.8);
        check(layout.resetSelected(List.of(FOOD)).empty());
    }

    private static void invalidInputs() {
        HudLayout moved = HudLayout.DEFAULT.update(Map.of(HEALTH, HudRule.DEFAULT.offset(1, 0)));
        invalid(moved, object -> object.addProperty("snapping", "true"));
        invalid(moved, object -> object.addProperty("other", true));
        invalid(moved, object -> object.getAsJsonArray("elements").add("test:bar|NATIVE|0|0|1|false|NONE|"));
        invalid(moved, object -> object.getAsJsonArray("elements").add(element(object, HEALTH)));
        invalid(moved, object -> {
            JsonArray elements = object.getAsJsonArray("elements");
            while (elements.size() <= 4096) {
                elements.add(elements.get(0));
            }
        });
        invalid(moved, object -> element(object, HEALTH).addProperty("id", "foo"));
        invalid(moved, object -> element(object, HEALTH).addProperty("id", "test:" + "a".repeat(256)));
        invalid(moved, object -> element(object, HEALTH).addProperty("hidden", 0));
        invalid(moved, object -> element(object, HEALTH).addProperty("name", "Not a group"));
        invalid(moved, object -> rule(object, HEALTH).addProperty("link", "OVERLAY"));
        invalid(moved, object -> rule(object, HEALTH).addProperty("offsetX", 0));
        invalid(moved, object -> rule(object, HEALTH).addProperty("offsetX", Double.NaN));
        invalid(moved, object -> rule(object, HEALTH).addProperty("offsetY", HudRule.MAX_OFFSET + 1));
        invalid(moved, object -> rule(object, HEALTH).addProperty("scale", "1"));
        invalid(moved, object -> rule(object, HEALTH).addProperty("scale", 4.1));
        invalid(moved, object -> rule(object, HEALTH).addProperty("scale", Double.POSITIVE_INFINITY));
        invalid(moved, object -> rule(object, HEALTH).remove("opacity"));
        invalid(moved, object -> rule(object, HEALTH).addProperty("opacity", "0.5"));
        invalid(moved, object -> rule(object, HEALTH).addProperty("opacity", Double.NaN));
        invalid(moved, object -> rule(object, HEALTH).addProperty("opacity", 0));
        invalid(moved, object -> rule(object, HEALTH).addProperty("opacity", 1.01));
        invalid(moved, object -> rule(object, HEALTH).addProperty("locked", "false"));
        invalid(moved, object -> rule(object, HEALTH).addProperty("anchor", "missing"));
        invalid(moved, object -> rule(object, HEALTH).remove("offsetX"));
        HudLayout following = SPACE.link(moved, List.of(LABEL), HEALTH, Link.FULL);
        invalid(following, object -> rule(object, LABEL).addProperty("parent", LABEL));
        invalid(following, object -> rule(object, LABEL).addProperty("parent", "shatter:group/3"));
        invalid(following, object -> rule(object, LABEL).addProperty("scale", 5));
        invalid(following, object -> element(object, LABEL).addProperty("detached", true));
        HudLayout grouped = SPACE.link(moved, List.of(HEALTH), FOOD, Link.GROUP);
        String group = grouped.root(HEALTH);
        invalid(grouped, object -> rule(object, HEALTH).addProperty("parent", FOOD));
        invalid(grouped, object -> element(object, HEALTH).remove("original"));
        invalid(grouped, object -> element(object, group).addProperty("name", "坏\n名称"));
        invalid(grouped, object -> element(object, group).addProperty("name", "a".repeat(33)));
        invalid(grouped, object -> object.getAsJsonArray("elements").remove(element(object, HEALTH)));
        invalid(grouped, object -> object.getAsJsonArray("elements").remove(element(object, group)));
        check(grouped.equals(roundTrip(grouped)));
    }

    private static void merge() {
        HudLayout first = SPACE.link(HudLayout.DEFAULT.toggleSnap(), List.of(HEALTH), FOOD, Link.GROUP);
        String group = first.root(HEALTH);
        HudLayout base = first.renameGroup(group, "生命").toggleHidden(List.of(LABEL));
        HudLayout second = SPACE.link(HudLayout.DEFAULT, List.of(ENERGY), METER, Link.GROUP);
        check(second.root(ENERGY).equals(group));
        HudLayout linked = SPACE.link(second, List.of(LABEL), group, Link.FOLLOW);
        HudLayout incoming = linked.renameGroup(group, "能量").toggleHidden(List.of(group)).toggleLock(group);
        HudLayout merged = HudLayoutJson.merge(base, incoming);
        String other = merged.root(ENERGY);
        check(!other.equals(group) && merged.original(METER).parent().equals(other));
        check(merged.groupName(group).equals("生命") && merged.groupName(other).equals("能量"));
        check(merged.rule(LABEL).parent().equals(other) && !merged.hidden(LABEL) && merged.hidden(ENERGY));
        check(merged.locked(ENERGY) && !merged.locked(FOOD) && !merged.snapping());
        check(merged.equals(roundTrip(merged)) && base.hidden(LABEL));
        HudLayout following = SPACE.link(HudLayout.DEFAULT, List.of(ENERGY), FOOD, Link.FOLLOW);
        HudLayout reverse = SPACE.link(HudLayout.DEFAULT, List.of(FOOD), ENERGY, Link.FULL);
        rejected(() -> HudLayoutJson.merge(following, reverse));
        check(HudLayoutJson.merge(base, following).members(group).equals(base.members(group)));
        HudLayout overwritten = HudLayoutJson.merge(base, reverse);
        check(overwritten.members(group).isEmpty() && overwritten.rule(FOOD).parent().equals(ENERGY));
        check(overwritten.equals(roundTrip(overwritten)));
    }

    private static void selection() {
        HudLayout first = SPACE.link(HudLayout.DEFAULT, List.of(HEALTH), FOOD, Link.GROUP);
        String group = first.root(HEALTH);
        HudLayout grouped = first.toggleHidden(List.of(group)).toggleLock(group);
        HudLayout linked = SPACE.link(grouped, List.of(ENERGY), METER, Link.FOLLOW);
        check(HudLayoutJson.ids(linked).equals(Set.of(HEALTH, FOOD, ENERGY, METER)));
        check(HudLayoutJson.explicitIds(linked).equals(Set.of(HEALTH, FOOD, ENERGY)));
        rejected(() -> HudLayoutJson.select(linked, Set.of(HEALTH)));
        rejected(() -> HudLayoutJson.select(linked, Set.of(ENERGY)));
        check(HudLayoutJson.select(linked, Set.of(HEALTH, FOOD)).equals(grouped));
        check(HudLayoutJson.select(linked, HudLayoutJson.ids(linked)).equals(linked));
        HudLayout cleaned = HudLayoutJson.retain(linked, Set.of(HEALTH, ENERGY));
        check(cleaned.locked(HEALTH) && cleaned.hidden(HEALTH) && cleaned.members(group).isEmpty());
        check(cleaned.rule(ENERGY).link() == Link.NONE && cleaned.detached(ENERGY));
        check(cleaned.equals(roundTrip(cleaned)) && HudLayoutJson.retain(linked, Set.of()).empty());
        HudLayout extremes = HudLayout.DEFAULT.update(Map.of(FOOD, HudRule.DEFAULT.scale(0.25), ENERGY, HudRule.DEFAULT.scale(4)));
        HudLayout parent = SPACE.link(extremes, List.of(FOOD), HEALTH, Link.FULL);
        HudLayout chain = SPACE.link(parent, List.of(ENERGY), FOOD, Link.FULL);
        HudLayout remaining = HudLayoutJson.retain(chain, Set.of(FOOD, ENERGY));
        check(remaining.detached(FOOD) && remaining.rule(ENERGY).scale() == 16 && remaining.equals(roundTrip(remaining)));
    }

    private static JsonObject element(JsonObject object, String id) {
        for (var value : object.getAsJsonArray("elements")) {
            JsonObject element = value.getAsJsonObject();
            if (element.get("id").getAsString().equals(id)) {
                return element;
            }
        }
        throw new AssertionError("Missing HUD element: " + id);
    }

    private static JsonObject rule(JsonObject object, String id) {
        return element(object, id).getAsJsonObject("rule");
    }

    private static void invalid(HudLayout layout, Consumer<JsonObject> change) {
        JsonObject object = HudLayoutJson.write(layout);
        change.accept(object);
        rejected(() -> HudLayoutJson.read(object));
    }

    private static void rejected(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Invalid HUD layout accepted");
        } catch (IllegalArgumentException expected) {
            // 整份拒绝，不做部分导入。
        }
    }

    private static void check(boolean passed) {
        if (!passed) {
            throw new AssertionError("HUD JSON regression");
        }
    }
}
