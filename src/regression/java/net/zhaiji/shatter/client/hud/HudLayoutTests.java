package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class HudLayoutTests {
    private static final String FOOD = "minecraft:food_level";
    private static final String HEALTH = "minecraft:player_health";
    private static final String SATURATION = "appleskin:saturation_level";
    private static final String ENERGY = "example:meter/energy";
    private static final HudSpace SPACE = new HudSpace(Map.of(
            FOOD, new HudBox(170, 201, 251, 210), HEALTH, new HudBox(69, 201, 150, 210),
            SATURATION, new HudBox(226, 201, 251, 210), ENERGY, new HudBox(284, 8, 308, 32)), 320, 240);

    private HudLayoutTests() {}

    public static void run() {
        HudBindingTests.run();
        HudRule food = new HudRule(Anchor.NATIVE, 0, 0, 1, false, Link.FULL, FOOD);
        HudRule.installDefaults(Map.of(SATURATION, food, "appleskin:hunger_restored", food, "appleskin:exhaustion_level", food,
                "appleskin:health_restored", new HudRule(Anchor.NATIVE, 0, 0, 1, false, Link.FULL, HEALTH)));
        HudPlacementTests.run();
        independentGroups();
        groupNames();
        visibility();
        overlays();
        anchors();
        positioning();
        grouping();
        sharedLocks();
        lockedFollowers();
        resets();
        corners();
        slider();
        percentRoundTrips();
        edgeRecovery();
        history();
        snapping();
        configuration();
        System.out.println("Shatter: HUD overlays, anchors, positioning, grouping, locks, resets, corner resizing, slider limits, recovery, history, snapping and persistence passed");
    }

    private static void groupNames() {
        HudLayout grouped = SPACE.link(HudLayout.DEFAULT, List.of(FOOD), HEALTH, Link.GROUP);
        String group = grouped.root(FOOD);
        String name = "生命|饥饿 \"计量\"|hidden";
        HudLayout named = grouped.renameGroup(group, "　" + name + "  ");
        check(grouped.groupName(group).isEmpty() && !grouped.equals(named));
        check(named.groupName(group).equals(name) && named.groupName(FOOD).isEmpty());
        check(named.renameGroup(group, name) == named && named.renameGroup(FOOD, name) == named);
        check(named.renameGroup(named.nextGroup(), name) == named && named.renameGroup(null, name) == named);
        check(named.renameGroup(group, null) == named && named.renameGroup(group, "坏\n名称") == named);
        check(named.renameGroup(group, "\uD800") == named && named.renameGroup(group, "   ").equals(grouped));
        HudLayout restored = named.renameGroup(group, "其他").renameGroup(group, name);
        check(restored.equals(named) && restored.hashCode() == named.hashCode());
        String maximum = "组".repeat(31) + Character.toString(0x20000);
        check(named.renameGroup(group, maximum + "多余").groupName(group).equals(maximum));

        HudLayout changed = SPACE.move(named, List.of(group), -8, 3).toggleSnap().toggleHidden(List.of(group)).toggleLock(FOOD);
        check(changed.groupName(group).equals(name) && changed.resetUnlocked().equals(changed));
        check(changed.equals(HudLayout.read(changed.entries().reversed(), false)));
        check(named.entries().containsAll(grouped.entries()) && named.renameGroup(group, "").entries().equals(grouped.entries()));
        List<String> malformed = new ArrayList<>(grouped.entries());
        malformed.add(null);
        malformed.addAll(List.of("groupName|", "groupName|" + FOOD + "|无效", "groupName|" + group + "|坏\0名称",
                "groupName|" + grouped.nextGroup() + "|孤立"));
        check(HudLayout.read(malformed, true).equals(grouped));
        List<String> incomplete = named.entries().stream().filter(entry -> !entry.startsWith(HEALTH + "|")).toList();
        check(HudLayout.read(incomplete, true).equals(HudLayout.DEFAULT));

        HudLayout second = SPACE.link(SPACE.anchor(named, SATURATION, Anchor.NATIVE), List.of(ENERGY), SATURATION, Link.GROUP);
        String other = second.root(ENERGY);
        HudLayout both = second.renameGroup(other, "能量");
        check(both.groupName(group).equals(name) && both.groupName(other).equals("能量"));
        check(both.resetSelected(List.of(other)).equals(second));
        check(named.resetSelected(List.of(FOOD)).equals(grouped) && named.resetUnlocked().equals(HudLayout.DEFAULT));
        check(changed.resetAll().equals(HudLayout.DEFAULT.toggleSnap()));
        HudLayout separate = HudGroups.dissolve(SPACE, both, group);
        check(separate.groupName(group).isEmpty() && separate.groupName(other).equals("能量"));
        HudLayout regrouped = SPACE.link(separate, List.of(HEALTH), FOOD, Link.GROUP);
        check(regrouped.root(FOOD).equals(group) && regrouped.groupName(group).isEmpty());
        check(regrouped.equals(HudLayout.read(regrouped.entries(), true)));

        HudHistory history = new HudHistory(grouped);
        history.change(named, "", 1);
        history.undo();
        check(history.current().equals(grouped));
        history.redo();
        check(history.current().equals(named));
        System.out.println("Shatter: HUD group naming, persistence, reset and ID reuse passed");
    }

    private static void visibility() {
        HudLayout hidden = HudLayout.DEFAULT.toggleHidden(List.of(SATURATION));
        check(hidden.hidden(SATURATION) && !hidden.hidden(FOOD) && !hidden.empty());
        check(hidden.equals(HudLayout.read(hidden.entries(), true)));
        HudLayout both = hidden.toggleHidden(List.of(SATURATION, FOOD));
        check(both.explicitlyHidden(SATURATION) && both.hidden(FOOD));
        check(both.toggleHidden(List.of(FOOD, SATURATION)).equals(HudLayout.DEFAULT));
        HudLayout moved = SPACE.move(both, List.of(FOOD), -8, 13).toggleLock(FOOD);
        check(moved.resetUnlocked().equals(moved));
        HudLayout unlocked = moved.toggleLock(FOOD);
        check(moved.resetAll().empty() && unlocked.resetSelected(List.of(FOOD, SATURATION)).empty());
        check(unlocked.resetSelected(List.of(FOOD)).equals(hidden));
        check(unlocked.resetSelected(List.of(SATURATION)).equals(unlocked.toggleHidden(List.of(SATURATION))));
        check(moved.toggleHidden(List.of(FOOD)).rule(FOOD).equals(moved.rule(FOOD)));
        HudLayout grouped = SPACE.link(HudLayout.DEFAULT, List.of(HEALTH, FOOD), FOOD, Link.GROUP);
        String group = grouped.root(FOOD);
        HudLayout member = grouped.toggleHidden(List.of(FOOD));
        check(member.hidden(SATURATION) && !member.explicitlyHidden(SATURATION) && !member.hidden(HEALTH));
        HudLayout whole = member.toggleHidden(List.of(group));
        check(whole.hidden(FOOD) && whole.hidden(HEALTH) && whole.hidden(SATURATION));
        check(whole.equals(HudLayout.read(whole.entries(), true)) && whole.toggleHidden(List.of(group)).equals(member));
        HudLayout separate = HudGroups.dissolve(SPACE, whole, group);
        check(!separate.hidden(group) && separate.hidden(HEALTH) && separate.hidden(FOOD));
        check(separate.equals(HudLayout.read(separate.entries(), true)));
        HudLayout following = SPACE.link(whole, List.of(ENERGY), group, Link.FOLLOW);
        check(!following.hidden(ENERGY));
        HudHistory history = new HudHistory(grouped);
        history.change(whole, "", 1);
        history.undo();
        check(history.current().equals(grouped));
        history.redo();
        check(history.current().equals(whole));
        HudLayout missing = HudLayout.read(List.of("absent:bar|NATIVE|4|0|1|false|NONE||hidden",
                HEALTH + "|NATIVE|2|4|1|false|NONE||bad", group + "|NATIVE|0|0|1|false|NONE||TOP|1|1|1|hidden"), true);
        check(missing.hidden("absent:bar") && !missing.hidden(group) && missing.rule(HEALTH).equals(HudRule.DEFAULT));
        check(missing.equals(HudLayout.read(missing.entries(), true)) && missing.resetUnlocked().empty());
        System.out.println("Shatter: HUD visibility, group inheritance, overlays and persistence passed");
    }

    private static void overlays() {
        check(HudLayout.DEFAULT.empty());
        check(SPACE.transform(HudLayout.DEFAULT, FOOD).identity());
        HudLayout moved = HudLayout.DEFAULT.update(Map.of(FOOD, HudRule.DEFAULT.scale(1.55).offset(15, -8),
                HEALTH, HudRule.DEFAULT.scale(0.8).offset(7, 11)));
        for (String overlay : List.of(SATURATION, "appleskin:hunger_restored", "appleskin:exhaustion_level")) {
            check(SPACE.transform(moved, overlay).equals(SPACE.transform(moved, FOOD)));
            check(moved.root(overlay).equals(FOOD));
        }
        check(SPACE.transform(moved, "appleskin:health_restored").equals(SPACE.transform(moved, HEALTH)));
        HudLayout detached = SPACE.anchor(moved, SATURATION, Anchor.NATIVE);
        equal(SPACE.box(moved, SATURATION), SPACE.box(detached, SATURATION));
        HudLayout restored = HudLayout.read(detached.entries(), true);
        check(restored.rule(SATURATION).parent().isEmpty());
        check(restored.equals(detached));
        HudLayout independent = SPACE.move(restored, List.of(SATURATION), -10, 0);
        equal(SPACE.box(independent, SATURATION), SPACE.box(moved, SATURATION).move(-10, 0));
        equal(SPACE.box(independent, FOOD), SPACE.box(moved, FOOD));
        check(independent.update(Map.of(SATURATION, HudRule.initial(SATURATION))).equals(moved));
        check(SPACE.transform(moved, "appleskin:food_offset").identity());
        try {
            SPACE.link(moved, List.of(FOOD, SATURATION), SATURATION, Link.FOLLOW);
            throw new AssertionError("Overlay cycle not rejected");
        } catch (IllegalArgumentException expected) {
            check(moved.rule(FOOD).parent().isEmpty());
        }
    }

    private static void anchors() {
        String chat = "minecraft:chat";
        HudLayout messages = HudLayout.DEFAULT.update(Map.of(chat, HudRule.DEFAULT.scale(1.2).offset(36, -72)));
        for (int top : List.of(284, 230, 175)) {
            HudSpace shifted = new HudSpace(Map.of(chat, new HudBox(24, top, 356, 294)), 471, 353);
            equal(new HudBox(60, 222 - (294 - top) * 1.2, 458.4, 222), shifted.box(messages, chat));
        }
        for (Anchor anchor : Anchor.values()) {
            HudLayout moved = HudLayout.DEFAULT.update(Map.of(FOOD, HudRule.DEFAULT.offset(26, -13.75).scale(1.25)));
            HudLayout anchored = SPACE.anchor(moved, FOOD, anchor);
            HudBox before = SPACE.box(moved, FOOD);
            equal(before, SPACE.box(anchored, FOOD));
            for (int width : new int[]{320, 427, 640, 1280}) {
                for (int height : new int[]{240, 360, 720}) {
                    double horizontal = width - SPACE.width();
                    double vertical = height - SPACE.height();
                    HudSpace resized = new HudSpace(Map.of(FOOD, SPACE.bounds().get(FOOD).move(horizontal / 2, vertical)), width, height);
                    equal(before.move(horizontal * anchor.horizontal, vertical * (anchor == Anchor.NATIVE ? 1 : anchor.vertical)),
                            resized.box(anchored, FOOD));
                }
            }
            equal(before, SPACE.box(SPACE.anchor(anchored, FOOD, Anchor.NATIVE), FOOD));
        }
    }

    private static void positioning() {
        HudLayout start = HudLayout.DEFAULT.update(Map.of(FOOD, HudRule.DEFAULT.scale(1.25).offset(17, -24)));
        for (Anchor anchor : Anchor.values()) {
            if (anchor == Anchor.NATIVE) {
                continue;
            }
            HudLayout positioned = SPACE.position(start, SATURATION, anchor);
            HudRule rule = positioned.rule(FOOD);
            check(rule.anchor() == anchor && rule.offsetX() == 0 && rule.offsetY() == 0 && rule.scale() == 1.25);
            check(positioned.root(SATURATION).equals(FOOD));
            HudBox box = SPACE.box(positioned, FOOD);
            double left = (SPACE.width() - box.width()) * anchor.horizontal;
            double top = (SPACE.height() - box.height()) * anchor.vertical;
            equal(box, new HudBox(left, top, left + box.width(), top + box.height()));
            HudLayout shifted = SPACE.move(positioned, List.of(SATURATION), 7, -3);
            check(SPACE.position(shifted, FOOD, anchor).equals(positioned));
        }
        HudLayout following = SPACE.link(start, List.of(FOOD), HEALTH, Link.FOLLOW);
        check(SPACE.position(following, SATURATION, Anchor.LEFT) == following);
        HudLayout detached = SPACE.anchor(following, FOOD, Anchor.NATIVE);
        equal(SPACE.box(following, FOOD), SPACE.box(detached, FOOD));
        check(detached.rule(FOOD).link() == Link.NONE);
    }

    private static void grouping() {
        List<String> both = List.of(HEALTH, FOOD);
        HudLayout grouped = SPACE.link(HudLayout.DEFAULT, both, HEALTH, Link.GROUP);
        equal(SPACE.box(grouped, FOOD), SPACE.bounds().get(FOOD));
        HudLayout moved = SPACE.move(grouped, both, 8, -10);
        equal(SPACE.box(moved, FOOD), SPACE.bounds().get(FOOD).move(8, -10));
        HudLayout resized = SPACE.resize(moved, both, 1.5);
        check(SPACE.transform(resized, FOOD).scale() == 1.5);
        check(SPACE.transform(resized, FOOD).equals(SPACE.transform(resized, SATURATION)));
        check(SPACE.box(resized, FOOD).centerX() - SPACE.box(resized, HEALTH).centerX() == 151.5);
        HudLayout separate = HudGroups.dissolve(SPACE, resized, resized.root(HEALTH));
        HudLayout follow = SPACE.link(separate, both, HEALTH, Link.FOLLOW);
        equal(SPACE.box(follow, FOOD), SPACE.box(resized, FOOD));
        check(follow.adjustmentRoot(FOOD, both.reversed()).equals(HEALTH));
        check(follow.adjustmentRoot(SATURATION, List.of(SATURATION, HEALTH)).equals(HEALTH));
        check(follow.adjustmentRoot(FOOD, List.of(FOOD)).equals(FOOD));
        HudLayout larger = SPACE.resize(follow, List.of(HEALTH), 1.55 / 1.5);
        equal(SPACE.box(follow, FOOD), SPACE.box(larger, FOOD));
        check(Math.abs(SPACE.transform(larger, HEALTH).scale() - 1.55) < 0.00001);
        HudLayout smaller = SPACE.resize(follow, List.of(HEALTH), 0.5);
        equal(SPACE.box(follow, FOOD), SPACE.box(smaller, FOOD));
        HudLayout detached = SPACE.anchor(smaller, FOOD, Anchor.NATIVE);
        equal(SPACE.box(detached, FOOD), SPACE.box(smaller, FOOD));
        check(!detached.follows(FOOD, HEALTH));
        HudLayout locked = detached.update(Map.of(FOOD, detached.rule(FOOD).locked(true)));
        check(SPACE.move(locked, List.of(FOOD), 0, 20).equals(locked));
        check(SPACE.resize(locked, List.of(FOOD), 2).equals(locked));
        check(HudLayout.read(locked.entries(), true).equals(locked));
    }

    private static void independentGroups() {
        List<String> members = List.of(FOOD, HEALTH);
        HudLayout start = HudLayout.DEFAULT.update(Map.of(FOOD, HudRule.DEFAULT.offset(12, -18).scale(1.25),
                HEALTH, HudRule.DEFAULT.scale(0.85)));
        HudLayout grouped = SPACE.link(start, members, FOOD, Link.GROUP);
        String group = grouped.root(FOOD);
        check(HudLayout.isGroup(group) && grouped.root(HEALTH).equals(group) && grouped.root(SATURATION).equals(group));
        check(grouped.equals(SPACE.link(start, members.reversed(), HEALTH, Link.GROUP)));
        check(grouped.equals(HudLayout.read(grouped.entries(), true)));
        for (String member : members) {
            equal(SPACE.box(grouped, member), SPACE.box(start, member));
        }
        HudSpace inside = new HudSpace(SPACE.bounds(), SPACE.width(), SPACE.height(), group);
        List<String> whole = List.of(group);
        for (Anchor anchor : Anchor.values()) {
            HudLayout positioned = SPACE.position(grouped, group, anchor);
            HudLayout scaled = SPACE.resizeToPercent(positioned, whole, 140);
            HudBox range = SPACE.box(scaled, group);
            if (anchor != Anchor.NATIVE) {
                check(Math.abs(range.left() - (SPACE.width() - range.width()) * anchor.horizontal) < 1.0E-7);
                check(Math.abs(range.top() - (SPACE.height() - range.height()) * anchor.vertical) < 1.0E-7);
            }
            if (anchor == Anchor.RIGHT) {
                check(inside.move(scaled, List.of(FOOD), 100000, 0) == scaled);
            }
            HudLayout moved = inside.move(scaled, List.of(HEALTH), -19.5, 6);
            equal(SPACE.box(moved, HEALTH), SPACE.box(scaled, HEALTH).move(-19.5, 6));
            equal(SPACE.box(moved, FOOD), SPACE.box(scaled, FOOD));
            check(inside.move(moved, List.of(ENERGY), 5, 5) == moved);
            HudLayout resized = inside.resizeToPercent(moved, List.of(HEALTH), 150);
            equal(SPACE.box(resized, FOOD), SPACE.box(scaled, FOOD));
            check(Math.abs(SPACE.transform(resized, HEALTH).scale() - 1.5) < 1.0E-7);
            check(resized.equals(HudLayout.read(resized.entries(), true)));
            HudLayout resetMember = inside.apply(resized, Map.of(HEALTH, resized.original(HEALTH)));
            equal(SPACE.box(resetMember, HEALTH), SPACE.box(scaled, HEALTH));
            equal(SPACE.box(resetMember, FOOD), SPACE.box(scaled, FOOD));
            check(resized.resetSelected(whole).equals(grouped));
            HudLayout detached = HudGroups.dissolve(SPACE, resized, group);
            check(detached.members(group).isEmpty() && detached.equals(HudLayout.read(detached.entries(), true)));
            for (String member : members) {
                equal(SPACE.box(resized, member), SPACE.box(detached, member));
            }
            checkCorners(inside, scaled, List.of(HEALTH), List.of(HEALTH));
        }
        HudLayout legacy = HudLayout.read(List.of(FOOD + "|RIGHT|-3|11|1.4|false|NONE|",
                HEALTH + "|NATIVE|-101|-10|0.75|false|GROUP|" + FOOD,
                ENERGY + "|NATIVE|-5|13|1.25|false|GROUP|" + HEALTH), false);
        HudLayout migrated = HudGroups.migrate(SPACE, legacy);
        check(!migrated.snapping() && migrated.members(migrated.root(HEALTH)).size() == 3);
        for (String id : List.of(HEALTH, FOOD, ENERGY, SATURATION)) {
            equal(SPACE.box(migrated, id), SPACE.box(legacy, id));
        }
        check(HudLayout.read(migrated.entries(), false).equals(migrated));
        HudSpace partial = new HudSpace(Map.of(HEALTH, SPACE.bounds().get(HEALTH)), SPACE.width(), SPACE.height());
        check(HudGroups.migrate(partial, legacy).equals(legacy));
        check(HudGroups.dissolve(partial, grouped, group).equals(grouped));
        check(partial.resize(grouped, whole, 4).rule(group).scale() == 3.2);
        HudLayout follower = SPACE.link(grouped, whole, ENERGY, Link.FOLLOW);
        HudLayout shifted = SPACE.move(follower, List.of(ENERGY), -8, 7);
        equal(SPACE.box(shifted, group), SPACE.box(grouped, group).move(-8, 7));
        HudLayout adjusted = inside.move(shifted, List.of(FOOD), 2, 10);
        equal(SPACE.box(adjusted, HEALTH), SPACE.box(shifted, HEALTH));
        HudLayout tracking = SPACE.link(grouped, List.of(ENERGY), group, Link.FOLLOW).toggleLock(ENERGY);
        HudLayout changed = inside.move(tracking, List.of(HEALTH), -38, 6);
        equal(SPACE.box(tracking, ENERGY), SPACE.box(changed, ENERGY));
        HudLayout detached = HudGroups.dissolve(SPACE, changed, group);
        equal(SPACE.box(detached, ENERGY), SPACE.box(changed, ENERGY));
        check(detached.locked(ENERGY));
    }

    private static void sharedLocks() {
        HudLayout group = SPACE.link(HudLayout.DEFAULT, List.of(FOOD), HEALTH, Link.GROUP);
        HudLayout locked = group.toggleLock(SATURATION);
        for (String id : List.of(HEALTH, FOOD, SATURATION)) {
            check(locked.locked(id) && locked.toggleLock(id).equals(group));
            check(SPACE.move(locked, List.of(id), 20, 2).equals(locked));
            check(SPACE.resizeToPercent(locked, List.of(id), 150).equals(locked));
            check(SPACE.position(locked, id, Anchor.RIGHT).equals(locked));
            check(SPACE.anchor(locked, id, Anchor.NATIVE).equals(locked));
            check(SPACE.link(locked, List.of(id), ENERGY, Link.FOLLOW).equals(locked));
        }
        HudLayout mixed = SPACE.move(locked, List.of(FOOD, ENERGY), 4, 9);
        equal(SPACE.box(mixed, ENERGY), SPACE.box(locked, ENERGY).move(4, 9));
        equal(SPACE.box(mixed, FOOD), SPACE.box(locked, FOOD));
        HudLayout legacy = HudLayout.read(List.of(FOOD + "|NATIVE|101|0|1|true|GROUP|" + HEALTH,
                SATURATION + "|NATIVE|0|0|1|true|OVERLAY|" + FOOD), true);
        HudLayout migrated = HudGroups.migrate(SPACE, legacy);
        check(migrated.equals(locked));
        check(!migrated.rule(SATURATION).locked() && !migrated.rule(FOOD).locked() && migrated.rule(migrated.root(HEALTH)).locked());
        check(HudLayout.read(migrated.entries(), true).equals(locked));
        HudHistory history = new HudHistory(migrated);
        history.change(migrated.toggleLock(FOOD), "", 1);
        HudLayout detached = SPACE.anchor(history.current(), SATURATION, Anchor.NATIVE);
        history.change(detached.toggleLock(SATURATION), "", 2);
        check(history.current().locked(SATURATION) && !history.current().locked(FOOD));
        history.undo();
        check(history.current().equals(group));
        history.undo();
        check(history.current().equals(locked));
        history.redo();
        check(!history.current().locked(SATURATION));
    }

    private static void lockedFollowers() {
        HudLayout linked = SPACE.link(HudLayout.DEFAULT, List.of(FOOD), ENERGY, Link.FOLLOW);
        linked = SPACE.link(linked, List.of(HEALTH), SATURATION, Link.FOLLOW);
        HudLayout locked = linked.toggleLock(SATURATION).toggleLock(HEALTH);
        check(!locked.locked(ENERGY) && locked.locked(FOOD));
        List<String> parent = List.of(ENERGY);
        HudBox range = SPACE.resizeBounds(locked, parent);
        HudLayout changed = locked.update(Map.of(ENERGY, HudRule.DEFAULT.offset(11, 17).scale(1.25)));
        for (HudLayout result : List.of(SPACE.move(locked, parent, 5, 17), SPACE.resizeToPercent(locked, parent, 200),
                SPACE.resizeFromCorner(locked, parent, range, HudBox.Corner.BOTTOM_RIGHT, 14, 8),
                SPACE.position(locked, ENERGY, Anchor.BOTTOM), SPACE.protectLocked(locked, changed))) {
            check(!SPACE.box(result, ENERGY).equals(range));
            for (String id : List.of(FOOD, SATURATION, HEALTH)) {
                equal(SPACE.box(result, id), SPACE.box(locked, id));
            }
            check(result.rule(FOOD).link() == Link.FOLLOW && result.rule(HEALTH).equals(locked.rule(HEALTH)));
            check(SPACE.protectLocked(locked, result).equals(result));
            check(HudLayout.read(result.entries(), true).equals(result));
        }
        HudLayout moved = SPACE.move(locked.toggleLock(FOOD), parent, 12, -3);
        equal(SPACE.box(moved, FOOD), SPACE.box(locked, FOOD).move(12, -3));
        equal(SPACE.box(moved, HEALTH), SPACE.box(locked, HEALTH));
        HudLayout middleLocked = linked.toggleLock(FOOD);
        List<String> separate = List.of(ENERGY, HEALTH);
        HudLayout shifted = SPACE.move(middleLocked, separate, -3, 9);
        equal(SPACE.box(shifted, FOOD), SPACE.box(middleLocked, FOOD));
        equal(SPACE.box(shifted, HEALTH), SPACE.box(middleLocked, HEALTH).move(-3, 9));
        checkCorners(middleLocked, separate, separate);
        check(SPACE.move(locked, parent, HudRule.MAX_OFFSET, 0).equals(locked));
        HudSpace unmeasured = new HudSpace(Map.of(), SPACE.width(), SPACE.height());
        HudLayout pending = unmeasured.move(locked, parent, 9, 13);
        equal(SPACE.box(pending, FOOD), SPACE.box(locked, FOOD));
    }

    private static void resets() {
        String hidden = "absent:widget";
        HudLayout start = HudLayout.DEFAULT.toggleSnap().update(Map.of(HEALTH, HudRule.DEFAULT.offset(20, 5),
                FOOD, HudRule.DEFAULT.scale(1.5), ENERGY, HudRule.DEFAULT.offset(-30, 1), hidden, HudRule.DEFAULT.scale(2)));
        HudLayout grouped = SPACE.link(start, List.of(FOOD), HEALTH, Link.GROUP);
        HudLayout locked = grouped.toggleLock(FOOD);
        HudLayout local = locked.resetSelected(List.of(SATURATION, ENERGY));
        check(local.equals(locked.update(Map.of(ENERGY, HudRule.DEFAULT))));
        HudLayout soft = locked.resetUnlocked();
        check(soft.equals(local.update(Map.of(hidden, HudRule.DEFAULT))));
        check(soft.locked(SATURATION) && soft.rule(FOOD).equals(grouped.rule(FOOD)));
        check(locked.resetAll().empty() && !locked.resetAll().snapping());
        check(locked.toggleSnap().resetAll().equals(HudLayout.DEFAULT));
        HudLayout following = SPACE.link(grouped, List.of(ENERGY), SATURATION, Link.FOLLOW).toggleLock(ENERGY);
        check(following.resetUnlocked().equals(following.update(Map.of(hidden, HudRule.DEFAULT))));
        HudLayout reset = following.resetSelected(List.of(SATURATION));
        check(reset.members(reset.root(HEALTH)).size() == 2);
        equal(SPACE.box(reset, FOOD), SPACE.box(grouped, FOOD));
        equal(SPACE.box(SPACE.protectLocked(following, reset), ENERGY), SPACE.box(following, ENERGY));
        HudLayout detached = start.update(Map.of(SATURATION, HudRule.DEFAULT.offset(9, 5)));
        check(detached.resetSelected(List.of(SATURATION)).equals(start));
        HudLayout reverse = SPACE.link(detached, List.of(FOOD), SATURATION, Link.FOLLOW);
        HudLayout safe = reverse.resetSelected(List.of(SATURATION, ENERGY));
        check(safe.rule(SATURATION).equals(HudRule.DEFAULT) && safe.rule(ENERGY).equals(HudRule.DEFAULT));
        check(safe.rule(FOOD).equals(reverse.rule(FOOD)));
        check(reverse.resetSelected(List.of(SATURATION, FOOD)).rule(SATURATION).equals(HudRule.initial(SATURATION)));
        check(reverse.toggleLock(FOOD).resetUnlocked().rule(SATURATION).equals(detached.rule(SATURATION)));
    }

    private static void corners() {
        List<String> single = List.of(FOOD);
        List<String> both = List.of(FOOD, HEALTH);
        HudLayout layout = HudLayout.DEFAULT.update(Map.of(FOOD, HudRule.DEFAULT.scale(1.25).offset(-19.5, -31)));
        for (Anchor anchor : Anchor.values()) {
            HudLayout anchored = SPACE.anchor(layout, FOOD, anchor);
            checkCorners(anchored, single, single);
        }
        checkCorners(layout, both, both);
        checkCorners(layout, List.of(ENERGY), List.of(ENERGY));
        HudLayout group = SPACE.link(layout, both, FOOD, Link.GROUP);
        List<String> whole = List.of(group.root(FOOD));
        checkCorners(group, whole, both);
        HudLayout follow = SPACE.link(layout, both, FOOD, Link.FOLLOW);
        checkCorners(follow, single, single);
        checkCorners(follow, List.of(HEALTH), List.of(HEALTH));
        HudBox range = SPACE.resizeBounds(follow, single);
        HudLayout larger = SPACE.resizeFromCorner(follow, single, range, HudBox.Corner.BOTTOM_RIGHT, range.width(), range.height());
        equal(SPACE.box(larger, HEALTH), SPACE.box(follow, HEALTH).move(range.width() * 0.5, range.height() * 0.5));
        HudLayout locked = layout.update(Map.of(FOOD, layout.rule(FOOD).locked(true)));
        check(SPACE.resizeFromCorner(locked, single, range, HudBox.Corner.TOP_LEFT, 8, 4).equals(locked));
        check(SPACE.resizeFromCorner(layout, single, range, HudBox.Corner.TOP_LEFT, Double.NaN, 4).equals(layout));
        check(SPACE.resizeBounds(layout, List.of("missing:unused")) == null);
        HudBox combined = SPACE.resizeBounds(group, whole);
        HudLayout maximum = SPACE.resizeFromCorner(group, single, combined, HudBox.Corner.BOTTOM_RIGHT, 5000, 5000);
        HudLayout minimum = SPACE.resizeFromCorner(group, single, combined, HudBox.Corner.BOTTOM_RIGHT, -5000, -5000);
        check(SPACE.transform(maximum, FOOD).scale() == 4 && SPACE.transform(minimum, HEALTH).scale() == 0.25);
        equal(SPACE.resizeBounds(maximum, whole), scaled(combined, combined.left(), combined.top(), 3.2));
        equal(SPACE.resizeBounds(minimum, whole), scaled(combined, combined.left(), combined.top(), 0.25));
    }

    private static void checkCorners(HudLayout layout, List<String> roots, List<String> members) {
        checkCorners(SPACE, layout, roots, members);
    }

    private static void checkCorners(HudSpace space, HudLayout layout, List<String> roots, List<String> members) {
        HudBox range = space.resizeBounds(layout, roots);
        equal(range, space.union(layout, members));
        for (HudBox.Corner corner : HudBox.Corner.values()) {
            double pivotX = corner.pivotX(range);
            double pivotY = corner.pivotY(range);
            double dragX = range.centerX() - pivotX;
            double dragY = range.centerY() - pivotY;
            HudLayout resized = space.resizeFromCorner(layout, roots, range, corner, dragX, dragY);
            for (String id : members) {
                equal(space.box(resized, id), scaled(space.box(layout, id), pivotX, pivotY, 1.5));
            }
            check(space.transform(resized, SATURATION).equals(space.transform(resized, FOOD)));
            check(space.resizeFromCorner(layout, roots, range, corner, 0, 0).equals(layout));
            check(HudLayout.read(resized.entries(), true).equals(resized));
        }
    }

    private static HudBox scaled(HudBox box, double pivotX, double pivotY, double factor) {
        return box.transform(new HudTransform(factor, pivotX * (1 - factor), pivotY * (1 - factor)));
    }

    private static void slider() {
        List<String> selection = List.of(FOOD, HEALTH);
        HudLayout start = HudLayout.DEFAULT.update(Map.of(FOOD, HudRule.DEFAULT.scale(1.251), HEALTH, HudRule.DEFAULT.scale(2.502)));
        HudLayout limited = SPACE.resizeToPercent(start, selection, 400);
        check(limited.rule(HEALTH).scale() == 4 && limited.rule(FOOD).scale() == 2);
        HudSpace partial = new HudSpace(Map.of(FOOD, SPACE.bounds().get(FOOD)), SPACE.width(), SPACE.height());
        HudLayout partialResize = partial.resize(start, selection, 4);
        check(partialResize.rule(HEALTH).scale() == 4 && partialResize.rule(FOOD).scale() == 2);
        check(SPACE.resizeToPercent(start, selection, 125) == start);
        check(SPACE.resizeToPercent(start, List.of(), 300) == start);
        HudLayout smaller = SPACE.resizeToPercent(start, selection, 50);
        check(Math.abs(smaller.rule(HEALTH).scale() - 1) < 1.0E-9);
        check(Math.abs(smaller.rule(FOOD).scale() - 0.5) < 1.0E-9);
        for (int percent = 25; percent <= 400; percent++) {
            List<String> single = List.of(HEALTH);
            HudLayout changed = SPACE.resizeToPercent(HudLayout.DEFAULT, single, percent);
            check(SPACE.resizeToPercent(changed, single, 100).empty());
        }
        check(!SPACE.outside(HudLayout.DEFAULT, selection));
        check(!SPACE.outside(HudLayout.DEFAULT, List.of("absent:unknown")));
        check(SPACE.outside(SPACE.move(start, selection, -320, 0), selection));
        check(SPACE.outside(SPACE.move(HudLayout.DEFAULT, selection, 0, 31), selection));
        HudLayout clipped = SPACE.move(HudLayout.DEFAULT, List.of(HEALTH), -90, 0);
        HudLayout group = SPACE.link(clipped, selection, FOOD, Link.GROUP);
        check(!SPACE.outside(clipped, List.of(FOOD)));
        check(SPACE.outside(group, List.of(group.root(FOOD))));
    }

    private static void percentRoundTrips() {
        List<String> selection = List.of(FOOD, HEALTH);
        HudLayout grouped = SPACE.link(HudLayout.DEFAULT, selection, FOOD, Link.GROUP);
        String group = grouped.root(FOOD);
        HudLayout scaled = SPACE.resizeToPercent(grouped, List.of(group), 145);
        HudSpace inside = new HudSpace(SPACE.bounds(), SPACE.width(), SPACE.height(), group);
        for (int step : List.of(1, 5)) {
            for (int percent = 25; percent <= 400 - step; percent++) {
                checkRoundTrip(SPACE, HudLayout.DEFAULT, List.of(FOOD), percent, step);
                checkRoundTrip(SPACE, HudLayout.DEFAULT, selection, percent, step);
                checkRoundTrip(inside, scaled, List.of(FOOD), percent, step);
            }
        }
        HudLayout precise = SPACE.resize(HudLayout.DEFAULT, List.of(FOOD), 1.250001);
        check(precise.rule(FOOD).scale() == 1.250001);
    }

    private static void checkRoundTrip(HudSpace space, HudLayout initial, List<String> selection, int percent, int step) {
        HudLayout saved = space.resizeToPercent(initial, selection, percent);
        HudLayout changed = space.resizeToPercent(saved, selection, percent + step);
        check(!changed.equals(saved));
        HudLayout restored = space.resizeToPercent(changed, selection, percent);
        if (!restored.equals(saved)) {
            throw new AssertionError("Round trip at " + percent + "% with step " + step + ": " + saved.entries() + " -> " + restored.entries());
        }
    }

    private static void edgeRecovery() {
        String hotbar = "minecraft:hotbar";
        List<String> selection = List.of(hotbar);
        HudSpace space = new HudSpace(Map.of(hotbar, new HudBox(68, 217, 252, 240)), 320, 240);
        HudLayout layout = HudLayout.DEFAULT;
        for (int percent = 101; percent <= 174; percent++) {
            layout = space.resizeToPercent(layout, selection, percent);
            boolean widerThanScreen = 184 * percent > space.width() * 100;
            if (space.outside(layout, selection) != widerThanScreen) {
                throw new AssertionError("Unexpected hotbar recovery at " + percent + "%: " + space.box(layout, hotbar));
            }
        }
        for (int percent = 169; percent >= 25; percent -= 5) {
            layout = space.resizeToPercent(layout, selection, percent);
            check(!space.outside(layout, selection));
        }
        for (Anchor anchor : List.of(Anchor.TOP_LEFT, Anchor.BOTTOM_RIGHT)) {
            HudLayout flush = space.position(layout, hotbar, anchor);
            double outward = anchor == Anchor.TOP_LEFT ? -0.001 : 0.001;
            check(!space.outside(flush, selection));
            check(space.outside(space.move(flush, selection, outward, 0), selection));
            check(space.outside(space.move(flush, selection, 0, outward), selection));
        }
    }

    private static void history() {
        HudHistory history = new HudHistory(HudLayout.DEFAULT);
        for (int index = 0; index < 12; index++) {
            history.change(SPACE.move(history.current(), List.of(FOOD), 1, 0), "key", index * 75);
        }
        check(history.current().rule(FOOD).offsetX() == 12);
        history.change(history.current().toggleSnap(), "", 910);
        history.undo();
        check(history.current().snapping());
        history.undo();
        check(history.current().empty() && !history.canUndo());
        history.redo();
        history.change(SPACE.move(history.current(), List.of(HEALTH), -10, 0), "key", 980);
        check(!history.canRedo());
        history.undo();
        check(history.current().rule(FOOD).offsetX() == 12);
    }

    private static void snapping() {
        HudSnap snap = new HudSnap();
        List<HudBox> targets = List.of(new HudBox(0, 0, 320, 240), new HudBox(50, 50, 110, 65));
        equal(snap.align(new HudBox(113, 69, 132, 78), targets, 1), new HudBox(110, 65, 129, 74));
        equal(snap.align(new HudBox(117, 72, 136, 81), targets, 1), new HudBox(110, 65, 129, 74));
        equal(snap.align(new HudBox(118, 73, 137, 82), targets, 1), new HudBox(118, 73, 137, 82));
        check(Double.isNaN(snap.guideX()) && Double.isNaN(snap.guideY()));
        equal(snap.align(new HudBox(3, 118, 22, 126), targets, 0.5), new HudBox(3, 116, 22, 124));
        snap.clear();
        equal(snap.align(new HudBox(154, 0, 170, 10), targets, 1), new HudBox(152, 0, 168, 10));
    }

    private static void configuration() {
        HudLayout parsed = HudLayout.read(List.of("incomplete", FOOD + "|NATIVE|NaN|1|1|false|NONE|",
                HEALTH + "|LEFT|2|3|Infinity|false|NONE|", "uninstalled:bar|NATIVE|1.5|3|2|true|NONE|",
                ENERGY + "|NATIVE|3|4|1|false|FOLLOW|" + ENERGY), false);
        check(!parsed.snapping() && parsed.rule(FOOD).equals(HudRule.DEFAULT));
        check(parsed.rule(HEALTH).equals(HudRule.DEFAULT));
        check(parsed.rule("uninstalled:bar").locked());
        check(parsed.rule(ENERGY).parent().isEmpty());
        HudLayout restored = HudLayout.read(parsed.entries(), parsed.snapping());
        check(restored.rule("uninstalled:bar").equals(parsed.rule("uninstalled:bar")));
        check(SPACE.transform(restored, ENERGY).identity());
        String missing = "shatter:group/27";
        HudLayout incomplete = HudLayout.read(List.of(
                FOOD + "|NATIVE|0|0|1|false|FOLLOW|" + SATURATION,
                SATURATION + "|NATIVE|0|0|1|false|GROUP|" + missing + "|NATIVE|0|0|1",
                HEALTH + "|NATIVE|1|2|1|false|GROUP|" + missing + "|NATIVE|1|2|1",
                ENERGY + "|NATIVE|3|4|1|false|NONE|"), true);
        check(incomplete.rule(HEALTH).equals(HudRule.DEFAULT) && incomplete.rule(SATURATION).parent().isEmpty());
        check(incomplete.rule(ENERGY).offsetX() == 3 && incomplete.equals(HudLayout.read(incomplete.entries(), true)));
        HudLayout extreme = HudLayout.DEFAULT.update(Map.of(HEALTH, HudRule.DEFAULT.offset(HudRule.MAX_OFFSET, 0),
                FOOD, HudRule.DEFAULT.offset(HudRule.MAX_OFFSET, 0)));
        HudLayout boundary = SPACE.link(extreme, List.of(HEALTH, FOOD), FOOD, Link.GROUP);
        check(HudLayout.isGroup(boundary.root(FOOD)) && boundary.equals(HudLayout.read(boundary.entries(), true)));
        HudLayout overflow = SPACE.move(extreme, List.of(HEALTH, FOOD), 0, HudRule.MAX_OFFSET);
        check(SPACE.link(overflow, List.of(HEALTH, FOOD), FOOD, Link.GROUP) == overflow);
    }

    private static void equal(HudBox first, HudBox second) {
        if (Math.abs(first.left() - second.left()) + Math.abs(first.top() - second.top())
                + Math.abs(first.right() - second.right()) + Math.abs(first.bottom() - second.bottom()) > 0.00001) {
            throw new AssertionError(first + " != " + second);
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("HUD layout regression");
        }
    }
}
