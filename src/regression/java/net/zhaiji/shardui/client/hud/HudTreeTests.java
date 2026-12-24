package net.zhaiji.shardui.client.hud;

import net.zhaiji.shardui.client.hud.HudRule.Anchor;
import net.zhaiji.shardui.client.hud.HudRule.Link;
import net.zhaiji.shardui.client.hud.HudTree.Kind;
import net.zhaiji.shardui.client.hud.HudTree.Row;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HudTreeTests {
    private static final String TARGET = "test:target";
    private static final String METER = "test:meter";
    private static final String LABEL = "test:label";
    private static final String OTHER = "test:other";
    private static final String GROUP = "shardui:group/1";
    private static final String CONTAINER = "test:container";

    private HudTreeTests() {}

    public static void run() {
        followers();
        members();
        containers();
        selectionHistory();
        System.out.println("ShardUI: HUD relation tree, ancestor filtering, missing targets, categories and selection history passed");
    }

    private static void selectionHistory() {
        HudRule member = link(Link.GROUP, GROUP);
        HudLayout grouped = HudLayout.DEFAULT.update(Map.of(GROUP, HudRule.DEFAULT, METER, member, LABEL, member));
        Set<String> checked = new LinkedHashSet<>(List.of(OTHER, METER, LABEL, TARGET));
        HudTree.restoreSelection(checked, HudLayout.DEFAULT, grouped, false, id -> true);
        if (!List.copyOf(checked).equals(List.of(OTHER, GROUP, TARGET))) {
            throw new AssertionError("Undo must replace the checked members with one group: " + checked);
        }
        HudTree.restoreSelection(checked, grouped, HudLayout.DEFAULT, false, id -> true);
        if (!List.copyOf(checked).equals(List.of(OTHER, LABEL, METER, TARGET))) {
            throw new AssertionError("Redo must expand the group in place: " + checked);
        }
        HudTree.restoreSelection(checked, HudLayout.DEFAULT, grouped, false, id -> true);
        checked.remove(GROUP);
        HudTree.restoreSelection(checked, grouped, HudLayout.DEFAULT, false, id -> true);
        if (!List.copyOf(checked).equals(List.of(OTHER, TARGET))) {
            throw new AssertionError("Unchecked members must not reappear: " + checked);
        }
        checked.add(GROUP);
        HudLayout reused = HudLayout.DEFAULT.update(Map.of(GROUP, HudRule.DEFAULT, "test:new1", member, "test:new2", member));
        HudTree.restoreSelection(checked, grouped, reused, false, id -> !LABEL.equals(id));
        if (!List.copyOf(checked).equals(List.of(OTHER, TARGET, METER))) {
            throw new AssertionError("A reused group ID must not transfer checks to new members: " + checked);
        }
        HudTree.restoreSelection(checked, HudLayout.DEFAULT, grouped, true, grouped.members(GROUP)::contains);
        if (!checked.equals(Set.of(METER))) {
            throw new AssertionError("Group editing must target individual members: " + checked);
        }
    }

    private static HudRule link(Link link, String parent) {
        return new HudRule(Anchor.NATIVE, 0, 0, 1, false, link, parent);
    }

    private static void followers() {
        HudLayout layout = HudLayout.DEFAULT.update(Map.of(METER, link(Link.FOLLOW, TARGET), LABEL, link(Link.FULL, METER)));
        List<String> ids = List.of(LABEL, OTHER, METER, TARGET);
        Row target = new Row(TARGET, Kind.ELEMENT, 0, true);
        Row meter = new Row(METER, Kind.ELEMENT, 1, true);
        Row label = new Row(LABEL, Kind.ELEMENT, 2, false);
        Row other = new Row(OTHER, Kind.ELEMENT, 0, false);
        expect(HudTree.rows(layout, ids, id -> null, ids::contains, id -> true, Set.of()), target, meter, label, other);
        expect(HudTree.rows(layout, ids, id -> null, ids::contains, id -> true, Set.of(METER)), target, meter, other);
        expect(HudTree.rows(layout, ids, id -> null, ids::contains, LABEL::equals, Set.of()), target, meter, label);
        expect(HudTree.rows(layout, ids, id -> null, ids::contains, id -> false, Set.of()));
        expect(HudTree.rows(layout, List.of(LABEL, METER), id -> null, id -> !TARGET.equals(id), LABEL::equals, Set.of()),
                new Row(TARGET, Kind.MISSING, 0, true), meter, label);
    }

    private static void members() {
        HudLayout layout = HudLayout.DEFAULT.update(Map.of(GROUP, link(Link.FOLLOW, TARGET), METER, link(Link.GROUP, GROUP),
                LABEL, link(Link.GROUP, GROUP), OTHER, link(Link.FULL, METER)));
        List<String> ids = List.of(TARGET, GROUP, OTHER);
        Row target = new Row(TARGET, Kind.ELEMENT, 0, true);
        Row group = new Row(GROUP, Kind.ELEMENT, 1, true);
        Row meter = new Row(METER, Kind.ELEMENT, 2, true);
        Row other = new Row(OTHER, Kind.ELEMENT, 3, false);
        expect(HudTree.rows(layout, ids, id -> METER.equals(id) ? CONTAINER : null, id -> true, id -> true, Set.of()),
                target, group, new Row(LABEL, Kind.ELEMENT, 2, false), meter, other);
        expect(HudTree.rows(layout, ids, id -> null, id -> true, OTHER::equals, Set.of()), target, group, meter, other);
        expect(HudTree.rows(layout, ids, id -> null, id -> true, METER::equals, Set.of()),
                target, group, new Row(METER, Kind.ELEMENT, 2, false));
    }

    private static void containers() {
        HudLayout layout = HudLayout.DEFAULT.update(Map.of(OTHER, link(Link.FULL, CONTAINER)));
        List<String> ids = List.of(METER, LABEL, OTHER);
        Row category = new Row(CONTAINER, Kind.CONTAINER, 0, true);
        Row missing = new Row(CONTAINER, Kind.MISSING, 0, true);
        Row other = new Row(OTHER, Kind.ELEMENT, 1, false);
        expect(HudTree.rows(layout, ids, id -> CONTAINER, ids::contains, id -> true, Set.of()),
                category, new Row(METER, Kind.ELEMENT, 1, false), new Row(LABEL, Kind.ELEMENT, 1, false), missing, other);
        expect(HudTree.rows(layout, ids, id -> CONTAINER, ids::contains, id -> true, Set.of(category.key())), category, missing, other);
    }

    private static void expect(List<Row> actual, Row... expected) {
        if (!actual.equals(List.of(expected))) {
            throw new AssertionError("Expected " + List.of(expected) + ", got " + actual);
        }
    }
}
