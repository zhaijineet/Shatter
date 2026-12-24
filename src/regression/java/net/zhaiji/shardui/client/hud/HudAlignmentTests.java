package net.zhaiji.shardui.client.hud;

import net.zhaiji.shardui.client.hud.HudAlignment.Action;
import net.zhaiji.shardui.client.hud.HudAlignment.Reference;
import net.zhaiji.shardui.client.hud.HudRule.Link;

import java.util.List;
import java.util.Map;

public final class HudAlignmentTests {
    private static final String FIRST = "alignment:first";
    private static final String MIDDLE = "alignment:middle";
    private static final String LAST = "alignment:last";
    private static final String SMALL = "alignment:small";
    private static final List<String> SELECTION = List.of(MIDDLE, LAST, FIRST);
    private static final HudSpace SPACE = new HudSpace(Map.of(
            FIRST, new HudBox(10, 20, 30, 30), MIDDLE, new HudBox(60, 50, 90, 70),
            LAST, new HudBox(150, 110, 160, 115), SMALL, new HudBox(190, 100, 193, 105)), 240, 160);

    private HudAlignmentTests() {}

    public static void run() {
        alignment();
        distribution();
        scaling();
        followers();
        groups();
        invalidOperations();
        System.out.println("ShardUI: HUD alignment, distribution, proportional sizing and atomic edits passed");
    }

    private static HudLayout arrange(Action action, Reference reference) {
        return HudAlignment.apply(SPACE, HudLayout.DEFAULT, SELECTION, false, action, reference, "", 4.5);
    }

    private static void alignment() {
        close(SPACE.box(arrange(Action.LEFT, Reference.SELECTION), LAST).left(), 10);
        close(SPACE.box(arrange(Action.CENTER_X, Reference.SELECTION), MIDDLE).centerX(), 85);
        close(SPACE.box(arrange(Action.RIGHT, Reference.FIRST), FIRST).right(), 90);
        close(SPACE.box(arrange(Action.TOP, Reference.FIRST), LAST).top(), 50);
        close(SPACE.box(arrange(Action.CENTER_Y, Reference.SCREEN), FIRST).centerY(), 80);
        HudLayout aligned = arrange(Action.BOTTOM, Reference.SCREEN);
        for (String id : SELECTION) {
            close(SPACE.box(aligned, id).bottom(), 160);
            close(SPACE.box(aligned, id).left(), SPACE.bounds().get(id).left());
        }
        check(HudAlignment.apply(SPACE, aligned, SELECTION, false, Action.BOTTOM, Reference.SCREEN, "", 0) == aligned);
        HudHistory history = new HudHistory(HudLayout.DEFAULT);
        history.change(aligned, "", 0);
        history.undo();
        check(history.current() == HudLayout.DEFAULT && !history.canUndo());
        history.redo();
        check(history.current() == aligned);
    }

    private static void distribution() {
        HudLayout horizontal = arrange(Action.DISTRIBUTE_X, Reference.SELECTION);
        close(SPACE.box(horizontal, MIDDLE).left(), 75);
        close(SPACE.box(horizontal, MIDDLE).top(), 50);
        close(SPACE.box(horizontal, LAST).right(), 160);
        HudLayout vertical = arrange(Action.DISTRIBUTE_Y, Reference.SCREEN);
        close(SPACE.box(vertical, FIRST).top(), 0);
        close(SPACE.box(vertical, MIDDLE).top(), 72.5);
        close(SPACE.box(vertical, LAST).bottom(), 160);
        HudLayout fixed = arrange(Action.GAP_X, Reference.FIRST);
        close(SPACE.box(fixed, MIDDLE).left(), 60);
        close(SPACE.box(fixed, FIRST).right(), 55.5);
        close(SPACE.box(fixed, LAST).left(), 94.5);
        HudLayout centered = arrange(Action.GAP_Y, Reference.SCREEN);
        close(SPACE.box(centered, FIRST).top(), 58);
        close(SPACE.box(centered, LAST).bottom(), 102);
        HudLayout locked = HudLayout.DEFAULT.toggleLock(MIDDLE);
        HudLayout spaced = HudAlignment.apply(SPACE, locked, List.of(LAST, FIRST), false, Action.GAP_X, Reference.LOCKED, MIDDLE, 4.5);
        check(spaced.equals(fixed.toggleLock(MIDDLE)));
        HudLayout aligned = HudAlignment.apply(SPACE, locked, SELECTION, false, Action.RIGHT, Reference.LOCKED, MIDDLE, 0);
        check(locked.rule(MIDDLE).equals(aligned.rule(MIDDLE)));
        close(SPACE.box(aligned, LAST).right(), 90);
        close(SPACE.box(aligned, FIRST).right(), 90);
    }

    private static void scaling() {
        HudLayout width = arrange(Action.MATCH_WIDTH, Reference.FIRST);
        close(SPACE.box(width, FIRST).width(), 30);
        close(SPACE.box(width, FIRST).height(), 15);
        close(SPACE.box(width, LAST).width(), 30);
        HudLayout height = arrange(Action.MATCH_HEIGHT, Reference.FIRST);
        close(SPACE.box(height, LAST).height(), 20);
        close(SPACE.box(height, LAST).width(), 40);
        close(SPACE.box(height, FIRST).width(), 40);
        check(height.rule(MIDDLE).equals(HudRule.DEFAULT));
        for (Reference reference : List.of(Reference.SELECTION, Reference.SCREEN)) {
            check(arrange(Action.MATCH_WIDTH, reference).equals(width));
            check(arrange(Action.MATCH_HEIGHT, reference).equals(height));
            HudLayout reversed = HudAlignment.apply(SPACE, HudLayout.DEFAULT, SELECTION.reversed(), false,
                    Action.MATCH_WIDTH, reference, MIDDLE, 0);
            check(reversed.rule(FIRST).equals(HudRule.DEFAULT));
            close(SPACE.box(reversed, MIDDLE).width(), 20);
            close(SPACE.box(reversed, LAST).width(), 20);
        }
        HudLayout locked = HudLayout.DEFAULT.toggleLock(FIRST).toggleLock(LAST);
        HudLayout matched = HudAlignment.apply(SPACE, locked, List.of(MIDDLE, LAST), false,
                Action.MATCH_HEIGHT, Reference.LOCKED, FIRST, 0);
        close(SPACE.box(matched, MIDDLE).height(), 10);
        check(matched.rule(FIRST).equals(locked.rule(FIRST)) && matched.rule(LAST).equals(locked.rule(LAST)));
        HudLayout linked = SPACE.link(HudLayout.DEFAULT, List.of(SMALL), LAST, Link.FULL);
        HudLayout constrained = linked.update(Map.of(SMALL, linked.rule(SMALL).scale(2)));
        rejected("range", () -> HudAlignment.apply(SPACE, constrained, SELECTION, false, Action.MATCH_WIDTH, Reference.FIRST, "", 0));
    }

    private static void followers() {
        HudLayout linked = SPACE.link(HudLayout.DEFAULT, List.of(MIDDLE), FIRST, Link.FOLLOW);
        HudLayout chain = SPACE.link(linked, List.of(LAST), MIDDLE, Link.FOLLOW);
        HudLayout moved = HudAlignment.apply(SPACE, chain, List.of(LAST, FIRST, FIRST), false, Action.LEFT, Reference.SCREEN, "", 0);
        close(SPACE.box(moved, FIRST).left(), 0);
        close(SPACE.box(moved, LAST).left(), 140);
        check(moved.rule(LAST).equals(chain.rule(LAST)));
        HudLayout locked = chain.toggleLock(MIDDLE);
        HudLayout protectedLayout = HudAlignment.apply(SPACE, locked, SELECTION, false, Action.TOP, Reference.SCREEN, "", 0);
        check(SPACE.box(protectedLayout, MIDDLE).equals(SPACE.box(locked, MIDDLE)));
        close(SPACE.box(protectedLayout, FIRST).top(), 0);
        close(SPACE.box(protectedLayout, LAST).top(), 0);
        HudLayout anchored = SPACE.position(chain, FIRST, HudRule.Anchor.TOP_LEFT);
        rejected("selection", () -> HudAlignment.apply(SPACE, anchored, List.of(LAST, FIRST), false,
                Action.MATCH_WIDTH, Reference.FIRST, "", 0));
        for (String lock : List.of(MIDDLE, LAST)) {
            HudLayout before = anchored.toggleLock(lock);
            HudLayout after = HudAlignment.apply(SPACE, before, List.of(LAST, FIRST), false,
                    Action.MATCH_WIDTH, Reference.FIRST, "", 0);
            close(SPACE.box(after, FIRST).width(), 10);
            check(!after.rule(lock).equals(before.rule(lock)));
            check(SPACE.box(after, lock).equals(SPACE.box(before, lock)));
            check(SPACE.box(after, LAST).equals(SPACE.box(before, LAST)));
        }
        HudLayout full = SPACE.link(HudLayout.DEFAULT, List.of(LAST), FIRST, Link.FULL);
        check(HudAlignment.firstReference(full, List.of(), false).isEmpty());
        check(HudAlignment.firstReference(full, List.of(LAST, MIDDLE), false).equals(LAST));
        check(HudAlignment.firstReference(full, List.of(LAST, FIRST, MIDDLE), false).equals(FIRST));
        check(HudAlignment.firstReference(chain, SELECTION, false).equals(FIRST));
        HudLayout filtered = HudAlignment.apply(SPACE, full, List.of(LAST, MIDDLE), false, Action.RIGHT, Reference.SCREEN, "", 0);
        check(filtered.rule(FIRST).equals(full.rule(FIRST)) && filtered.rule(LAST).equals(full.rule(LAST)));
        close(SPACE.box(filtered, MIDDLE).right(), 240);
        HudLayout referenced = HudAlignment.apply(SPACE, full, List.of(LAST, MIDDLE), false, Action.RIGHT, Reference.FIRST, "", 0);
        close(SPACE.box(referenced, MIDDLE).right(), 160);
        check(referenced.rule(FIRST).equals(full.rule(FIRST)) && referenced.rule(LAST).equals(full.rule(LAST)));
        HudLayout matched = HudAlignment.apply(SPACE, full, List.of(LAST, FIRST, MIDDLE), false,
                Action.MATCH_WIDTH, Reference.SELECTION, "", 0);
        check(SPACE.box(matched, LAST).equals(SPACE.box(full, LAST)) && matched.rule(FIRST).equals(full.rule(FIRST)));
        close(SPACE.box(matched, MIDDLE).width(), SPACE.box(full, LAST).width());
        HudSpace missing = new HudSpace(Map.of(FIRST, SPACE.bounds().get(FIRST), MIDDLE, SPACE.bounds().get(MIDDLE)), 240, 160);
        rejected("bounds", () -> HudAlignment.apply(missing, full, List.of(LAST, FIRST, MIDDLE), false,
                Action.MATCH_WIDTH, Reference.SCREEN, "", 0));
    }

    private static void groups() {
        HudLayout grouped = SPACE.link(HudLayout.DEFAULT, List.of(FIRST), MIDDLE, Link.GROUP);
        String group = grouped.root(FIRST);
        check(HudAlignment.firstReference(grouped, SELECTION, false).equals(group));
        check(HudAlignment.firstReference(grouped, List.of(FIRST, MIDDLE), true).equals(FIRST));
        HudLayout aligned = HudAlignment.apply(SPACE, grouped, SELECTION, false, Action.RIGHT, Reference.SELECTION, "", 0);
        close(SPACE.box(aligned, group).right(), 160);
        close(SPACE.box(aligned, FIRST).left(), 80);
        check(aligned.rule(FIRST).equals(grouped.rule(FIRST)) && aligned.rule(MIDDLE).equals(grouped.rule(MIDDLE)));
        HudLayout scaled = SPACE.resize(grouped, List.of(group), 1.5);
        HudSpace inside = new HudSpace(SPACE.bounds(), SPACE.width(), SPACE.height(), group);
        HudLayout edited = HudAlignment.apply(inside, scaled, List.of(FIRST, MIDDLE), true, Action.LEFT, Reference.FIRST, "", 0);
        close(SPACE.box(edited, MIDDLE).left(), SPACE.box(scaled, FIRST).left());
        check(SPACE.box(edited, FIRST).equals(SPACE.box(scaled, FIRST)));
        HudSpace incomplete = new HudSpace(Map.of(FIRST, SPACE.bounds().get(FIRST)), 240, 160);
        rejected("bounds", () -> HudAlignment.apply(incomplete, grouped, List.of(group), false, Action.LEFT, Reference.SCREEN, "", 0));
    }

    private static void invalidOperations() {
        HudLayout original = HudLayout.DEFAULT;
        rejected("selection", () -> HudAlignment.apply(SPACE, original, List.of(FIRST, FIRST), false, Action.GAP_X, Reference.SCREEN, "", 0));
        rejected("locked", () -> HudAlignment.apply(SPACE, original.toggleLock(FIRST), List.of(FIRST), false, Action.TOP, Reference.SCREEN, "", 0));
        rejected("reference", () -> HudAlignment.apply(SPACE, original, SELECTION, false, Action.LEFT, Reference.LOCKED, LAST, 0));
        for (Reference reference : List.of(Reference.SCREEN, Reference.SELECTION, Reference.FIRST)) {
            rejected("bounds", () -> HudAlignment.apply(SPACE, original, List.of("alignment:missing", FIRST, LAST), false,
                    Action.MATCH_HEIGHT, reference, FIRST, 0));
            rejected("selection", () -> HudAlignment.apply(SPACE, original, List.of(FIRST), false,
                    Action.MATCH_WIDTH, reference, FIRST, 0));
        }
        rejected("bounds", () -> HudAlignment.apply(SPACE, original, List.of(MIDDLE, "alignment:missing"), false, Action.TOP, Reference.SCREEN, "", 0));
        for (double gap : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY, 1000}) {
            rejected("gap", () -> HudAlignment.apply(SPACE, original, SELECTION, false, Action.GAP_Y, Reference.SELECTION, "", gap));
        }
        HudSpace invalid = new HudSpace(SPACE.bounds(), 0, 160);
        rejected("bounds", () -> HudAlignment.apply(invalid, original, SELECTION, false, Action.TOP, Reference.SCREEN, "", 0));
        HudSpace wide = new HudSpace(SPACE.bounds(), 100000, 160);
        rejected("range", () -> HudAlignment.apply(wide, original, SELECTION, false, Action.RIGHT, Reference.SCREEN, "", 0));
        HudLayout overlapping = arrange(Action.LEFT, Reference.SELECTION);
        rejected("gap", () -> HudAlignment.apply(SPACE, overlapping, SELECTION, false, Action.DISTRIBUTE_X, Reference.SELECTION, "", 0));
        HudHistory history = new HudHistory(original);
        rejected("range", () -> history.change(HudAlignment.apply(SPACE, original, List.of(MIDDLE, FIRST, SMALL), false,
                Action.MATCH_WIDTH, Reference.FIRST, "", 0), "", 0));
        check(history.current() == original && !history.canUndo());
    }

    private static void rejected(String reason, Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected alignment failure: " + reason);
        } catch (IllegalArgumentException exception) {
            check(exception.getMessage().equals("shardui.hud.align.error." + reason));
        }
    }

    private static void close(double actual, double expected) {
        if (!(Math.abs(actual - expected) < 1.0E-8)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
