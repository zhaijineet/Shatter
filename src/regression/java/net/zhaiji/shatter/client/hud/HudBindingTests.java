package net.zhaiji.shatter.client.hud;

import com.google.gson.JsonObject;
import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;
import net.zhaiji.shatter.client.hud.HudSpace.RestoreStatus;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static net.zhaiji.shatter.client.hud.HudLayoutJsonTests.roundTrip;

final class HudBindingTests {
    private static final String TARGET = "test:target";
    private static final String CHILD = "test:child";
    private static final String METER = "test:meter";
    private static final String LABEL = "test:label";
    private static final HudSpace SPACE = new HudSpace(Map.of(
            TARGET, new HudBox(40, 80, 160, 100), CHILD, new HudBox(110, 81, 160, 101),
            METER, new HudBox(180, 120, 220, 140), LABEL, new HudBox(225, 122, 261, 138)), 320, 240);

    private HudBindingTests() {}

    static void run() {
        registeredDefaults();
        restoreDirectFollowers();
        restoreRestrictions();
        missingProvider();
        restoreScaleLimits();
        missingTarget();
        detachSafety();
        scaleLimits();
        fullAdjustment();
        groupTarget();
        dissolveFollowers();
        resetSelection();
        pendingBounds();
        changingBounds();
        invalidChains();
        System.out.println("Shatter: HUD default bindings, full and position follow, groups, cycles and detach persistence passed");
    }

    private static HudRule full(String parent) {
        return new HudRule(Anchor.NATIVE, 0, 0, 1, false, Link.FULL, parent);
    }

    private static void registeredDefaults() {
        HudLayout initial = HudLayout.DEFAULT;
        HudRule.installDefaults(Map.of(CHILD, full(TARGET)));
        check(initial.empty() && !initial.active() && HudLayoutJson.ids(initial).isEmpty());
        check(!initial.requiresBounds(TARGET) && !initial.requiresBounds(CHILD));
        HudLayout translated = SPACE.move(initial, List.of(TARGET), 7, -11);
        check(translated.active() && !translated.requiresBounds(TARGET) && !translated.requiresBounds(CHILD));
        check(translated.transform(CHILD, Map.of(), 320, 240).equals(new HudTransform(1, 7, -11)));
        check(SPACE.resize(translated, List.of(TARGET), 2).requiresBounds(TARGET));
        check(!translated.toggleLock(CHILD).toggleLock(TARGET).requiresBounds(CHILD));
        HudRule position = new HudRule(Anchor.NATIVE, 50, -16, 1, false, Link.FOLLOW, CHILD);
        HudRule.installDefaults(Map.of(CHILD, full(TARGET), METER, position, LABEL, full(METER)));
        check(initial.empty() && initial.active() && HudLayoutJson.ids(initial).isEmpty());
        check(initial.requiresBounds(CHILD) && initial.requiresBounds(METER));
        check(!initial.requiresBounds(TARGET) && !initial.requiresBounds(LABEL));
        check(initial.followers(TARGET).equals(List.of(CHILD)) && initial.followers(CHILD).equals(List.of(METER)));
        equal(SPACE.box(initial, METER), new HudBox(165, 65, 205, 85));
        HudLayout moved = SPACE.move(initial, List.of(CHILD), 4, 8);
        equal(SPACE.box(moved, METER), SPACE.box(initial, METER).move(4, 8));
        HudLayout hidden = moved.toggleLock(TARGET).toggleHidden(List.of(TARGET));
        check(hidden.hidden(CHILD) && hidden.locked(CHILD) && !hidden.locked(METER) && !hidden.hidden(METER));
        check(hidden.followers(TARGET).equals(List.of(CHILD)));
        HudLayout unbound = SPACE.anchor(initial, METER, Anchor.NATIVE);
        check(!unbound.requiresBounds(CHILD) && !unbound.requiresBounds(METER));
        check(unbound.followers(CHILD).isEmpty() && unbound.followers(METER).equals(List.of(LABEL)));
        equal(SPACE.box(unbound, METER), SPACE.box(initial, METER));
        check(unbound.restoreBinding(METER).empty() && unbound.resetSelected(List.of(METER)).empty());
        HudLayout custom = SPACE.link(initial, List.of(METER), TARGET, Link.FULL);
        check(custom.followers(TARGET).equals(List.of(CHILD, METER)) && custom.followers(CHILD).isEmpty());
        check(custom.restoreBinding(METER).equals(initial));
        HudLayout locked = moved.toggleLock(METER);
        equal(SPACE.box(SPACE.move(locked, List.of(TARGET), 12, -17), METER), SPACE.box(locked, METER));
    }

    private static void restoreDirectFollowers() {
        HudRule overlay = full(TARGET).offset(2, -7);
        HudRule position = new HudRule(Anchor.NATIVE, 52, -8, 1, false, Link.FOLLOW, TARGET);
        HudRule.installDefaults(Map.of(CHILD, overlay, METER, position, LABEL, full(CHILD)));
        HudLayout initial = HudLayout.DEFAULT;
        check(initial.relatedFollowers(TARGET).equals(List.of(CHILD, METER)));
        HudLayout custom = initial.toggleSnap().toggleHidden(List.of(CHILD, METER)).update(Map.of(
                TARGET, HudRule.DEFAULT.scale(2).offset(12, -5), CHILD, HudRule.DEFAULT.scale(1.25).offset(-3, 7),
                METER, full(CHILD).scale(1.5), LABEL, full(CHILD).offset(4, 9), "test:other", full(TARGET)));
        check(custom.followers(TARGET).equals(List.of("test:other")));
        check(custom.relatedFollowers(TARGET).equals(List.of(CHILD, METER, "test:other")));
        check(custom.relatedFollowers(CHILD).equals(List.of(LABEL, METER)));
        check(SPACE.restoreStatus(custom, "test:other") == RestoreStatus.UNCHANGED);
        check(SPACE.restoreStatus(custom, CHILD) == RestoreStatus.READY && SPACE.restoreStatus(custom, METER) == RestoreStatus.READY);
        check(SPACE.restoreBindings(custom, List.of()) == custom);
        check(SPACE.restoreBindings(custom, List.of("test:other")) == custom);
        HudLayout restored = SPACE.restoreBindings(custom, custom.relatedFollowers(TARGET));
        check(restored.equals(SPACE.restoreBindings(custom, List.of(METER, CHILD, METER))));
        check(restored.rule(CHILD).equals(overlay) && !restored.detached(CHILD));
        check(restored.rule(METER).equals(position.scale(1.875)));
        check(restored.rule(TARGET).equals(custom.rule(TARGET)) && restored.rule(LABEL).equals(custom.rule(LABEL)));
        check(restored.rule("test:other").equals(custom.rule("test:other")) && !restored.snapping());
        check(restored.explicitlyHidden(CHILD) && restored.explicitlyHidden(METER) && roundTrip(restored).equals(restored));
        check(SPACE.restoreStatus(restored, METER) == RestoreStatus.UNCHANGED);
        check(SPACE.restoreBindings(restored, restored.relatedFollowers(TARGET)) == restored);
        equal(SPACE.box(SPACE.anchor(restored, CHILD, Anchor.NATIVE), CHILD), SPACE.box(restored, CHILD));
        equal(SPACE.box(SPACE.anchor(restored, METER, Anchor.NATIVE), METER), SPACE.box(restored, METER));
        HudHistory history = new HudHistory(custom);
        history.change(restored, "", 1);
        history.undo();
        check(history.current().equals(custom) && !history.canUndo());
        history.redo();
        check(history.current().equals(restored));
        HudRule.installDefaults(Map.of());
    }

    private static void restoreRestrictions() {
        Map<String, HudRule> defaults = Map.of(CHILD, full(TARGET), METER, full(TARGET));
        HudRule.installDefaults(defaults, SPACE.bounds().keySet());
        HudLayout detached = HudLayout.DEFAULT.update(Map.of(CHILD, HudRule.DEFAULT.offset(7, 11), METER, HudRule.DEFAULT));
        HudLayout locked = detached.toggleLock(CHILD);
        check(SPACE.restoreStatus(locked, CHILD) == RestoreStatus.LOCKED);
        check(SPACE.restoreStatus(detached.toggleLock(TARGET), METER) == RestoreStatus.LOCKED);
        HudLayout redirected = SPACE.link(detached, List.of(CHILD), LABEL, Link.FOLLOW).toggleLock(LABEL);
        check(SPACE.restoreStatus(redirected, CHILD) == RestoreStatus.LOCKED);
        check(!redirected.locked(CHILD) && redirected.relationLocked(CHILD) && !SPACE.canDetach(redirected, CHILD));
        check(SPACE.anchor(redirected, CHILD, Anchor.NATIVE) == redirected);
        check(SPACE.link(redirected, List.of(CHILD), TARGET, Link.FULL).equals(redirected));
        check(SPACE.link(redirected, List.of(CHILD), TARGET, Link.GROUP).equals(redirected));
        check(SPACE.canDetach(redirected.toggleLock(LABEL), CHILD));
        check(SPACE.restoreBindings(locked, List.of(CHILD)) == locked);
        HudLayout partial = SPACE.restoreBindings(locked, locked.relatedFollowers(TARGET));
        check(partial.rule(CHILD).equals(locked.rule(CHILD)) && partial.rule(METER).equals(full(TARGET)));
        HudLayout grouped = SPACE.link(detached, List.of(CHILD), LABEL, Link.GROUP);
        check(SPACE.restoreStatus(grouped, CHILD) == RestoreStatus.GROUPED);
        check(SPACE.restoreBindings(grouped, List.of(CHILD)) == grouped);
        HudLayout reverse = SPACE.link(detached, List.of(TARGET), CHILD, Link.FULL);
        check(SPACE.restoreStatus(reverse, CHILD) == RestoreStatus.CYCLE);
        check(SPACE.restoreBindings(reverse, List.of(CHILD)) == reverse);
        HudLayout downstream = SPACE.link(detached, List.of(LABEL), CHILD, Link.FOLLOW).toggleLock(LABEL);
        HudSpace pending = new HudSpace(Map.of(), 320, 240);
        check(pending.restoreStatus(detached, CHILD) == RestoreStatus.READY);
        check(pending.restoreStatus(downstream, CHILD) == RestoreStatus.UNMEASURED);
        HudLayout restored = SPACE.restoreBindings(downstream, List.of(CHILD));
        check(restored.rule(CHILD).equals(full(TARGET)) && restored.locked(LABEL));
        equal(SPACE.box(restored, LABEL), SPACE.box(downstream, LABEL));
        HudRule.installDefaults(defaults, List.of(TARGET, CHILD, METER));
        HudLayout suspended = roundTrip(detached.update(Map.of(TARGET, HudRule.DEFAULT.scale(4), LABEL, full(CHILD).scale(2))));
        check(SPACE.restoreStatus(suspended, CHILD) == RestoreStatus.SCALE);
        check(SPACE.restoreBindings(suspended, List.of(CHILD)) == suspended);
        for (String unavailable : List.of(TARGET, CHILD)) {
            HudRule.installDefaults(defaults, SPACE.bounds().keySet().stream().filter(id -> !id.equals(unavailable)).toList());
            HudLayout missing = roundTrip(detached);
            check(SPACE.restoreStatus(missing, CHILD) == RestoreStatus.UNAVAILABLE);
            check(SPACE.restoreBindings(missing, List.of(CHILD)) == missing);
        }
        HudRule.installDefaults(Map.of());
    }

    private static void missingProvider() {
        Map<String, HudRule> defaults = Map.of(CHILD, full(TARGET));
        HudRule.installDefaults(defaults);
        HudLayout hidden = HudLayout.DEFAULT.toggleHidden(List.of(CHILD));
        HudLayout detached = SPACE.anchor(HudLayout.DEFAULT, CHILD, Anchor.NATIVE);
        check(!detached.empty() && !detached.active() && detached.rule(CHILD).equals(HudRule.DEFAULT));
        JsonObject visibleSettings = HudLayoutJson.write(detached);
        JsonObject hiddenSettings = HudLayoutJson.write(detached.toggleHidden(List.of(CHILD)));
        JsonObject inheritedSettings = HudLayoutJson.write(hidden);
        HudRule.installDefaults(Map.of());
        HudLayout missing = HudLayoutJson.read(visibleSettings);
        check(missing.detached(CHILD) && !missing.empty() && HudLayoutJson.write(missing).equals(visibleSettings));
        check(missing.toggleLock(CHILD).toggleLock(CHILD).equals(missing));
        check(roundTrip(missing.toggleLock(CHILD)).toggleLock(CHILD).equals(missing));
        HudLayout moved = SPACE.move(missing, List.of(CHILD), 7, -22);
        check(SPACE.move(roundTrip(moved), List.of(CHILD), -7, 22).equals(missing));
        check(missing.resetSelected(List.of(CHILD)).empty());
        HudLayout grouped = SPACE.link(missing, List.of(CHILD), METER, Link.GROUP);
        String group = grouped.root(CHILD);
        check(HudLayout.isGroup(group));
        for (HudLayout saved : List.of(grouped, roundTrip(grouped))) {
            check(HudGroups.dissolve(SPACE, saved, group).equals(missing));
        }
        HudLayout ungrouped = HudGroups.dissolve(SPACE, roundTrip(grouped), group);
        HudLayout missingHidden = HudLayoutJson.read(hiddenSettings);
        check(HudLayoutJson.write(missingHidden.toggleHidden(List.of(CHILD))).equals(visibleSettings));
        HudLayout inherited = HudLayoutJson.read(inheritedSettings);
        HudRule.installDefaults(defaults);
        check(roundTrip(ungrouped).equals(detached));
        check(roundTrip(inherited).equals(hidden));
        HudLayout restored = roundTrip(missingHidden);
        check(restored.rule(CHILD).equals(HudRule.DEFAULT) && restored.hidden(CHILD));
        check(restored.restoreBinding(CHILD).equals(hidden));
        HudLayout reverse = SPACE.link(detached, List.of(TARGET), CHILD, Link.FULL);
        rejected(() -> reverse.restoreBinding(CHILD));
        check(reverse.resetAll().empty() && reverse.resetUnlocked().empty());
        HudRule.installDefaults(Map.of());
    }

    private static void missingTarget() {
        HudRule.installDefaults(Map.of(), List.of(CHILD, METER, LABEL));
        HudLayout missing = roundTrip(HudLayout.DEFAULT.update(Map.of(
                TARGET, HudRule.DEFAULT.offset(11, 8).scale(2).locked(true),
                CHILD, full(TARGET).offset(7, 9).scale(1.5),
                METER, new HudRule(Anchor.NATIVE, 23, 4, 1.75, false, Link.FOLLOW, TARGET))).toggleHidden(List.of(TARGET)));
        check(!missing.hidden(CHILD) && !missing.locked(CHILD) && missing.root(CHILD).equals(CHILD));
        check(missing.rule(CHILD).parent().equals(TARGET) && missing.rule(METER).parent().equals(TARGET));
        check(SPACE.transform(missing, CHILD).identity() && SPACE.transform(missing, METER).scale() == 1.75);
        check(missing.toggleLock(CHILD).toggleLock(CHILD).equals(missing));
        check(SPACE.canDetach(missing, CHILD) && SPACE.canDetach(missing, METER));
        HudLayout detached = SPACE.anchor(missing, CHILD, Anchor.NATIVE);
        check(SPACE.anchor(missing, METER, Anchor.NATIVE).rule(METER).equals(HudRule.DEFAULT.scale(1.75)));
        HudRule.installDefaults(Map.of(CHILD, full(TARGET)), SPACE.bounds().keySet());
        HudLayout restored = roundTrip(missing);
        check(restored.hidden(CHILD) && restored.locked(CHILD) && restored.root(CHILD).equals(TARGET));
        HudLayout unbound = roundTrip(detached);
        check(!unbound.hidden(CHILD) && !unbound.locked(CHILD) && unbound.rule(CHILD).link() == Link.NONE);
        check(unbound.restoreBinding(CHILD) == unbound && unbound.resetSelected(List.of(CHILD)).rule(CHILD).link() == Link.NONE);
        check(unbound.resetUnlocked().rule(CHILD).link() == Link.NONE);
        check(unbound.toggleLock(TARGET).restoreBinding(CHILD).rule(CHILD).equals(full(TARGET)));
        for (Link link : List.of(Link.FULL, Link.FOLLOW)) {
            check(SPACE.link(unbound, List.of(LABEL), TARGET, link) == unbound);
        }
        HudRule.installDefaults(Map.of());
    }

    private static void detachSafety() {
        HudSpace unknown = new HudSpace(Map.of(), 320, 240);
        HudSpace parent = new HudSpace(Map.of(TARGET, SPACE.bounds().get(TARGET)), 320, 240);
        HudSpace child = new HudSpace(Map.of(CHILD, SPACE.bounds().get(CHILD)), 320, 240);
        HudLayout full = SPACE.link(HudLayout.DEFAULT, List.of(CHILD), TARGET, Link.FULL);
        HudLayout moved = SPACE.move(full, List.of(TARGET), 7, 3);
        check(unknown.canDetach(moved, CHILD));
        check(SPACE.link(moved, List.of(CHILD), METER, Link.GROUP) == moved);
        equal(SPACE.box(unknown.anchor(moved, CHILD, Anchor.NATIVE), CHILD), SPACE.box(moved, CHILD));
        HudLayout scaled = SPACE.resize(moved, List.of(TARGET), 2);
        HudLayout position = SPACE.link(scaled, List.of(CHILD), TARGET, Link.FOLLOW);
        HudSpace partial = new HudSpace(Map.of(CHILD, SPACE.bounds().get(CHILD), METER, SPACE.bounds().get(METER)), 320, 240);
        check(partial.link(position, List.of(CHILD), METER, Link.GROUP) == position);
        for (HudLayout layout : List.of(scaled, position)) {
            for (HudSpace space : List.of(unknown, parent, child)) {
                check(!space.canDetach(layout, CHILD) && space.anchor(layout, CHILD, Anchor.NATIVE) == layout);
            }
            check(SPACE.canDetach(layout, CHILD));
            equal(SPACE.box(SPACE.anchor(layout, CHILD, Anchor.NATIVE), CHILD), SPACE.box(layout, CHILD));
        }
        HudLayout grouped = SPACE.link(HudLayout.DEFAULT, List.of(METER), TARGET, Link.GROUP);
        String group = grouped.root(TARGET);
        HudSpace members = new HudSpace(Map.of(TARGET, SPACE.bounds().get(TARGET), METER, SPACE.bounds().get(METER)), 320, 240);
        for (Link link : List.of(Link.FULL, Link.FOLLOW)) {
            HudLayout linked = SPACE.resize(SPACE.link(grouped, List.of(CHILD), group, link), List.of(group), 2);
            check(HudGroups.dissolve(members, linked, group) == linked);
        }
    }

    private static void restoreScaleLimits() {
        HudRule.installDefaults(Map.of(CHILD, full(TARGET)));
        for (double scale : List.of(4.0, 0.25)) {
            HudLayout detached = SPACE.anchor(HudLayout.DEFAULT, CHILD, Anchor.NATIVE);
            HudLayout resized = detached.update(Map.of(CHILD, HudRule.DEFAULT.scale(scale), METER, HudRule.DEFAULT.scale(1 / scale)));
            HudLayout linked = SPACE.link(resized, List.of(METER), CHILD, Link.FULL);
            check(SPACE.restoreStatus(linked, CHILD) == RestoreStatus.SCALE);
            check(SPACE.restoreBindings(linked, List.of(CHILD)) == linked);
            for (HudLayout next : List.of(linked.restoreBinding(CHILD), linked.resetSelected(List.of(CHILD)))) {
                int percent = scale > 1 ? 101 : 99;
                HudLayout adjusted = SPACE.resizeToPercent(next, List.of(TARGET), percent);
                check(SPACE.transform(adjusted, TARGET).scale() == percent / 100.0);
                check(next.equals(linked));
            }
            HudLayout compatible = SPACE.resize(linked, List.of(TARGET), scale);
            check(compatible.restoreBinding(CHILD).rule(CHILD).equals(full(TARGET)));
            check(linked.resetSelected(List.of(CHILD, METER)).empty());
        }
        HudRule.installDefaults(Map.of());
    }

    private static void scaleLimits() {
        for (double scale : List.of(0.25, 4.0)) {
            HudLayout extreme = HudLayout.DEFAULT.update(Map.of(TARGET, HudRule.DEFAULT.scale(scale), CHILD, HudRule.DEFAULT.scale(1 / scale)));
            HudLayout full = SPACE.link(extreme, List.of(CHILD), TARGET, Link.FULL);
            check(full.clampScale(TARGET, 1) == scale);
            check(full.resetSelected(List.of(TARGET)).equals(full));
            check(full.resetSelected(List.of(TARGET, CHILD)).empty());
            check(SPACE.resizeToPercent(full, List.of(TARGET), 100) == full);
            HudLayout grouped = SPACE.link(HudLayout.DEFAULT, List.of(TARGET), METER, Link.GROUP);
            String group = grouped.root(TARGET);
            HudLayout adjusted = SPACE.resize(grouped, List.of(group), scale).update(Map.of(CHILD, HudRule.DEFAULT.scale(1 / scale)));
            HudLayout bound = SPACE.link(adjusted, List.of(CHILD), group, Link.FULL);
            check(bound.clampScale(group, 1) == scale && bound.resetSelected(List.of(group)).equals(bound));
            HudLayout member = SPACE.link(adjusted, List.of(CHILD), TARGET, Link.FULL);
            check(member.clampScale(group, 1) == scale && member.resetSelected(List.of(group)).equals(member));
        }
    }

    private static void fullAdjustment() {
        HudLayout original = HudLayout.DEFAULT.update(Map.of(TARGET, HudRule.DEFAULT.scale(1.25).offset(11, 17),
                CHILD, HudRule.DEFAULT.scale(0.75).offset(-4, 5)));
        HudLayout full = SPACE.link(original, List.of(CHILD), TARGET, Link.FULL);
        equal(SPACE.box(full, CHILD), SPACE.box(original, CHILD));
        check(full.rule(TARGET).equals(original.rule(TARGET)) && full.root(CHILD).equals(TARGET));
        check(full.equals(roundTrip(full)) && !full.requiresBounds(CHILD));
        HudLayout moved = SPACE.move(full, List.of(CHILD, TARGET), 5, -16);
        equal(SPACE.box(moved, CHILD), SPACE.box(original, CHILD).move(5, -16));
        HudLayout scaled = SPACE.resize(moved, List.of(TARGET), 2);
        HudBox target = SPACE.box(moved, TARGET);
        equal(SPACE.box(scaled, CHILD), SPACE.box(moved, CHILD).transform(new HudTransform(2, -target.centerX(), -target.centerY())));
        Map<String, HudBox> changed = new HashMap<>(SPACE.bounds());
        changed.put(CHILD, new HudBox(135, 90, 156, 104));
        HudSpace dynamic = new HudSpace(changed, 320, 240);
        equal(dynamic.box(scaled, CHILD), changed.get(CHILD).transform(SPACE.transform(scaled, CHILD)));
        HudLayout chain = SPACE.link(scaled, List.of(METER), CHILD, Link.FULL);
        check(chain.root(METER).equals(TARGET) && chain.followers(TARGET).equals(List.of(CHILD)));
        HudLayout locked = chain.toggleLock(METER).toggleHidden(List.of(TARGET));
        check(locked.locked(CHILD) && locked.hidden(METER));
        check(SPACE.anchor(locked, CHILD, Anchor.NATIVE) == locked);
        check(SPACE.link(locked, List.of(CHILD), LABEL, Link.FOLLOW) == locked);
        HudLayout detached = SPACE.anchor(chain, CHILD, Anchor.NATIVE);
        check(detached.root(METER).equals(CHILD) && detached.rule(TARGET).equals(chain.rule(TARGET)));
        for (HudLayout next : List.of(detached, SPACE.link(chain, List.of(CHILD), LABEL, Link.FULL),
                SPACE.link(chain, List.of(CHILD), LABEL, Link.FOLLOW))) {
            for (String id : SPACE.bounds().keySet()) {
                equal(SPACE.box(next, id), SPACE.box(chain, id));
            }
            check(next.rule(TARGET).equals(chain.rule(TARGET)) && next.rule(METER).equals(chain.rule(METER)));
            check(roundTrip(next).equals(next));
        }
        HudHistory history = new HudHistory(chain);
        history.change(detached, "", 1);
        history.undo();
        check(history.current().equals(chain));
        history.redo();
        check(history.current().equals(detached));
        HudLayout extremes = HudLayout.DEFAULT.update(Map.of(TARGET, HudRule.DEFAULT.scale(0.25), CHILD, HudRule.DEFAULT.scale(4)));
        HudLayout limited = SPACE.link(extremes, List.of(CHILD), TARGET, Link.FULL);
        check(limited.rule(CHILD).scale() == 16 && limited.equals(roundTrip(limited)));
        check(SPACE.resize(limited, List.of(TARGET), 2) == limited);
        equal(SPACE.box(SPACE.anchor(limited, CHILD, Anchor.NATIVE), CHILD), SPACE.box(extremes, CHILD));
    }

    private static void groupTarget() {
        HudLayout grouped = SPACE.link(HudLayout.DEFAULT, List.of(CHILD), TARGET, Link.GROUP);
        String group = grouped.root(TARGET);
        check(grouped.followers(group).isEmpty() && grouped.requiresBounds(CHILD) && grouped.requiresBounds(TARGET));
        check(SPACE.link(grouped, List.of(group), METER, Link.FULL) == grouped);
        check(SPACE.link(grouped, List.of(TARGET), METER, Link.FOLLOW) == grouped);
        check(SPACE.anchor(grouped, CHILD, Anchor.NATIVE) == grouped);
        HudLayout full = SPACE.link(grouped, List.of(METER), group, Link.FULL);
        check(full.rule(METER).equals(full(group)) && SPACE.transform(full, METER).identity());
        HudLayout resized = SPACE.resize(SPACE.move(full, List.of(group), 12, -11), List.of(group), 1.5);
        HudBox origin = SPACE.box(grouped, group);
        equal(SPACE.box(resized, METER), SPACE.bounds().get(METER).transform(new HudTransform(1.5,
                12 - origin.centerX() / 2, -11 - origin.centerY() / 2)));
        HudLayout both = SPACE.link(resized, List.of(LABEL), group, Link.FOLLOW);
        check(both.followers(group).equals(List.of(LABEL, METER)));
        check(both.toggleLock(METER).locked(CHILD) && !both.toggleLock(METER).locked(LABEL));
        Map<String, HudTransform> cache = new HashMap<>();
        for (String id : List.of(METER, CHILD, LABEL, TARGET, group)) {
            check(SPACE.transform(both, id).equals(both.transform(id, SPACE.bounds(), 320, 240, cache)));
        }
        check(cache.size() == 5);
        HudLayout separate = HudGroups.dissolve(SPACE, both, group);
        for (String id : SPACE.bounds().keySet()) {
            check(separate.rule(id).link() == Link.NONE);
            equal(SPACE.box(separate, id), SPACE.box(both, id));
        }
        HudLayout following = SPACE.link(grouped, List.of(group), METER, Link.FOLLOW);
        HudSpace missing = new HudSpace(Map.of(TARGET, SPACE.bounds().get(TARGET), CHILD, SPACE.bounds().get(CHILD)), 320, 240);
        equal(missing.box(following, CHILD), SPACE.box(grouped, CHILD));
    }

    private static void dissolveFollowers() {
        HudLayout grouped = SPACE.link(HudLayout.DEFAULT, List.of(CHILD), TARGET, Link.GROUP);
        String group = grouped.root(TARGET);
        HudLayout scaled = grouped.update(Map.of(METER, HudRule.DEFAULT.scale(1.25), LABEL, HudRule.DEFAULT.scale(0.75)));
        HudLayout full = SPACE.link(scaled, List.of(METER), group, Link.FULL);
        HudLayout both = SPACE.link(full, List.of(LABEL), group, Link.FOLLOW);
        HudLayout moved = SPACE.resize(SPACE.move(both, List.of(group), 13, -9), List.of(group), 1.5);
        HudLayout hidden = moved.toggleHidden(List.of(group));
        HudLayout locked = hidden.toggleLock(LABEL);
        check(!locked.locked(group) && HudGroups.hasLockedFollower(locked, group));
        check(HudGroups.dissolve(SPACE, locked, group) == locked);
        check(!HudGroups.hasLockedFollower(hidden, group));
        HudLayout separate = HudGroups.dissolve(SPACE, hidden, group);
        check(separate.explicitlyHidden(METER) && !separate.hidden(LABEL));
        check(HudGroups.dissolve(SPACE, hidden.toggleHidden(List.of(LABEL)), group).explicitlyHidden(LABEL));
        for (String id : SPACE.bounds().keySet()) {
            check(separate.rule(id).link() == Link.NONE && separate.hidden(id) == hidden.hidden(id));
            equal(SPACE.box(separate, id), SPACE.box(hidden, id));
        }
        check(separate.equals(roundTrip(separate)));
        HudHistory history = new HudHistory(hidden);
        history.change(separate, "", 1);
        history.undo();
        check(history.current().equals(hidden) && !history.canUndo());
        history.redo();
        check(history.current().equals(separate));

        HudLayout chained = SPACE.link(full, List.of(LABEL), METER, Link.FULL).toggleHidden(List.of(group));
        HudLayout detached = HudGroups.dissolve(SPACE, chained, group);
        check(detached.rule(LABEL).equals(chained.rule(LABEL)) && detached.hidden(LABEL) && !detached.explicitlyHidden(LABEL));
        check(!detached.toggleHidden(List.of(METER)).hidden(LABEL));
        HudLayout attached = SPACE.link(grouped, List.of(LABEL), TARGET, Link.FOLLOW).toggleLock(LABEL);
        check(!HudGroups.hasLockedFollower(attached, group));
        HudLayout ungrouped = HudGroups.dissolve(SPACE, attached, group);
        check(ungrouped.members(group).isEmpty() && ungrouped.rule(LABEL).equals(attached.rule(LABEL)));
        equal(SPACE.box(ungrouped, LABEL), SPACE.box(attached, LABEL));
    }

    private static void resetSelection() {
        HudLayout positioned = SPACE.move(HudLayout.DEFAULT, List.of(TARGET), -3, 7);
        HudLayout linked = SPACE.link(positioned, List.of(CHILD), TARGET, Link.FULL);
        HudLayout chained = SPACE.link(linked, List.of(METER), CHILD, Link.FULL).toggleHidden(List.of(TARGET, CHILD, METER));
        HudLayout target = chained.resetSelected(List.of(TARGET));
        check(!target.hidden(TARGET) && target.explicitlyHidden(CHILD) && target.explicitlyHidden(METER));
        check(target.rule(CHILD).equals(chained.rule(CHILD)) && target.rule(METER).equals(chained.rule(METER)));
        HudLayout child = chained.resetSelected(List.of(CHILD));
        check(child.rule(CHILD).equals(HudRule.DEFAULT) && !child.hidden(CHILD));
        check(child.rule(TARGET).equals(chained.rule(TARGET)) && child.rule(METER).equals(chained.rule(METER)));
        check(child.explicitlyHidden(TARGET) && child.explicitlyHidden(METER));
        check(chained.resetSelected(List.of(CHILD, TARGET, METER)).empty());
        HudLayout grouped = SPACE.link(linked, List.of(TARGET), LABEL, Link.GROUP);
        String group = grouped.root(TARGET);
        HudLayout hidden = grouped.toggleHidden(List.of(TARGET, CHILD, group));
        check(hidden.resetSelected(List.of(group)).equals(grouped.toggleHidden(List.of(CHILD))));
        HudLayout locked = hidden.toggleLock(group);
        check(locked.resetSelected(List.of(CHILD, TARGET, group)).equals(locked));
    }

    private static void pendingBounds() {
        HudSpace pending = new HudSpace(Map.of(), 317, 211);
        HudLayout centered = pending.position(HudLayout.DEFAULT, LABEL, Anchor.CENTER);
        HudLayout moved = pending.move(centered, List.of(LABEL), 18.5, -23.25);
        HudLayout scaled = pending.resizeToPercent(moved, List.of(LABEL), 175);
        check(scaled.active() && scaled.requiresBounds(LABEL) && pending.box(scaled, LABEL) == null);
        check(pending.transform(scaled, LABEL).identity());
        HudLayout restored = roundTrip(scaled);
        check(restored.equals(scaled) && restored.rule(LABEL).anchor() == Anchor.CENTER);
        for (HudBox measured : List.of(new HudBox(12, 3, 32, 15), new HudBox(180, 140, 241, 183))) {
            for (int width : List.of(317, 640)) {
                HudSpace visible = new HudSpace(Map.of(LABEL, measured), width, 211);
                double centerX = width / 2.0 + 18.5;
                double centerY = 211 / 2.0 - 23.25;
                double halfWidth = measured.width() * 1.75 / 2;
                double halfHeight = measured.height() * 1.75 / 2;
                equal(visible.box(restored, LABEL), new HudBox(centerX - halfWidth, centerY - halfHeight,
                        centerX + halfWidth, centerY + halfHeight));
            }
        }
    }

    private static void changingBounds() {
        HudLayout layout = HudLayout.DEFAULT.update(Map.of(
                TARGET, HudRule.DEFAULT.scale(1.25), CHILD, full(TARGET),
                METER, new HudRule(Anchor.NATIVE, 12, -8, 0.75, false, Link.FOLLOW, CHILD), LABEL, full(METER)));
        check(layout.requiresBounds(TARGET) && layout.requiresBounds(CHILD) && layout.requiresBounds(METER));
        check(!layout.requiresBounds(LABEL));
        Map<String, HudTransform> cache = new HashMap<>();
        Map<String, HudBox> bounds = new HashMap<>(SPACE.bounds());
        bounds.remove(CHILD);
        check(layout.transform(LABEL, bounds, 320, 240, cache).identity());
        for (HudBox child : List.of(new HudBox(10, 200, 32, 222), new HudBox(280, 180, 310, 210))) {
            bounds.put(CHILD, child);
            cache.replaceAll((id, transform) -> null);
            HudTransform inherited = layout.transform(LABEL, bounds, 320, 240, cache);
            check(inherited == cache.get(METER) && cache.get(CHILD) == cache.get(TARGET));
            check(inherited.equals(layout.transform(METER, bounds, 320, 240)));
            HudBox target = child.transform(cache.get(TARGET));
            HudBox meter = bounds.get(METER).transform(inherited);
            check(meter.centerX() == target.centerX() + 12 && meter.centerY() == target.centerY() - 8);
            check(meter.width() == bounds.get(METER).width() * 0.75);
        }
    }

    private static void invalidChains() {
        HudRule.installDefaults(Map.of(CHILD, full(TARGET)));
        rejected(() -> HudRule.installDefaults(Map.of(CHILD, full(TARGET), TARGET, full(CHILD))));
        check(HudRule.initial(CHILD).equals(full(TARGET)));
        rejected(() -> SPACE.link(HudLayout.DEFAULT, List.of(TARGET), CHILD, Link.FULL));
        rejected(() -> HudLayout.DEFAULT.update(Map.of(CHILD, full(CHILD))));
        Map<String, HudRule> rules = new HashMap<>();
        for (int index = 1; index < HudBindings.MAX_DEPTH; index++) {
            String id = "test:node/" + index;
            String parent = index == 1 ? CHILD : "test:node/" + (index - 1);
            rules.put(id, full(parent));
        }
        check(HudBindings.depth(rules, "test:node/31") == HudBindings.MAX_DEPTH);
        rejected(() -> HudLayout.DEFAULT.update(rules));
        HudRule.installDefaults(Map.of());
        JsonObject maximumChain = HudLayoutJson.write(HudLayout.DEFAULT.update(rules));
        JsonObject reverse = HudLayoutJson.write(HudLayout.DEFAULT.update(Map.of(TARGET, full(CHILD))));
        HudRule.installDefaults(Map.of(CHILD, full(TARGET)));
        rejected(() -> HudLayoutJson.read(maximumChain));
        rejected(() -> HudLayoutJson.read(reverse));
        rules.put("test:node/1", HudRule.DEFAULT.locked(true));
        rules.put(TARGET, full("test:node/31"));
        rules.put(CHILD, HudRule.DEFAULT);
        HudLayout maximum = HudLayout.DEFAULT.update(rules);
        check(maximum.resetUnlocked().equals(maximum));
        HudLayout unlocked = maximum.toggleLock(TARGET);
        check(SPACE.restoreStatus(unlocked, CHILD) == RestoreStatus.CYCLE);
        check(SPACE.restoreBindings(unlocked, List.of(CHILD)) == unlocked);
        HudRule.installDefaults(Map.of());
    }

    private static void rejected(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected an invalid HUD dependency to be rejected");
        } catch (IllegalArgumentException expected) {
            // 编辑中的非法关系不得改变原布局。
        }
    }

    private static void equal(HudBox actual, HudBox expected) {
        if (Math.abs(actual.left() - expected.left()) + Math.abs(actual.top() - expected.top())
                + Math.abs(actual.right() - expected.right()) + Math.abs(actual.bottom() - expected.bottom()) > 1.0E-7) {
            throw new AssertionError(actual + " != " + expected);
        }
    }

    private static void check(boolean passed) {
        if (!passed) {
            throw new AssertionError("HUD binding regression");
        }
    }
}
