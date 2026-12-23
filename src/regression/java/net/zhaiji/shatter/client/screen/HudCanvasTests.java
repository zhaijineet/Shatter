package net.zhaiji.shatter.client.screen;

import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudRule;
import net.zhaiji.shatter.client.hud.HudRule.Link;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public final class HudCanvasTests {
    private HudCanvasTests() {}

    public static void run() {
        HudLayout layout = HudLayout.DEFAULT.update(Map.of(
                "overlay", linked(Link.FULL, "food"),
                "detail", linked(Link.FULL, "overlay"),
                "label", linked(Link.FOLLOW, "food"),
                "icon", linked(Link.FULL, "label")));
        expect(layout, List.of(), List.of("detail", "health", "overlay", "food", "label", "icon"), "health", "food", "label");
        expect(layout, List.of(), List.of("food", "detail"), "food");
        expect(layout, List.of(), List.of("detail", "overlay"), "overlay");
        expect(layout, List.of(), List.of("detail"), "detail");
        expect(layout, List.of(), List.of("food", "icon"), "food", "icon");
        expect(layout, List.of("food"), List.of("detail", "health"), "food", "health");
        expect(layout, List.of("overlay"), List.of("food", "detail", "overlay"), "overlay", "food");
        expect(layout.update(Map.of("overlay", HudRule.DEFAULT)), List.of(), List.of("food", "overlay"), "food", "overlay");

        String group = "shatter:group/1";
        HudLayout grouped = layout.update(Map.of(group, HudRule.DEFAULT, "food", linked(Link.GROUP, group),
                "health", linked(Link.GROUP, group)));
        expect(grouped, List.of(), List.of("detail", group), group);
        expect(grouped, List.of(), List.of("food", "health"), "food", "health");
        resetChoices();
        lockHints(layout.toggleLock("food").toggleLock("health"));
        expectLocks(grouped.toggleLock(group), List.of("detail"), 1, false, group);
    }

    private static void lockHints(HudLayout layout) {
        expectLocks(layout, List.of("food", "health"), 2, true, "");
        expectLocks(layout, List.of("detail"), 1, false, "food");
        expectLocks(layout, List.of("detail", "overlay"), 2, false, "food");
        expectLocks(layout, List.of("food", "detail"), 2, false, "food");
        expectLocks(layout, List.of("health", "overlay"), 2, false, "");
        expectLocks(layout, List.of("icon", "overlay"), 1, false, "");
        expectLocks(layout, List.of("icon"), 0, false, "");
        expectLocks(layout.toggleLock("label"), List.of("icon"), 1, false, "label");
    }

    private static void expectLocks(HudLayout layout, List<String> selection, int count, boolean direct, String source) {
        HudPanel.SelectionLocks locks = HudPanel.SelectionLocks.inspect(layout, selection);
        if (locks.count() != count || locks.direct() != direct || !locks.source().equals(source)) {
            throw new AssertionError("Unexpected lock hint for " + selection + ": " + locks);
        }
    }

    private static void resetChoices() {
        HudLayout original = HudLayout.DEFAULT;
        HudRule enlarged = HudRule.DEFAULT.scale(1.25);
        HudLayout size = original.update(Map.of("health", enlarged));
        HudLayout position = original.update(Map.of("health", HudRule.DEFAULT.offset(3, 4)));
        HudLayout both = original.update(Map.of("health", enlarged.offset(3, 4)));
        HudLayout multiple = size.update(Map.of("food", enlarged));
        HudLayout hidden = original.toggleHidden(List.of("health"));
        HudLayout hiddenSize = size.toggleHidden(List.of("health"));
        if (HudEditor.Reset.choose(original, original, original, original) != HudEditor.Reset.NONE
                || HudEditor.Reset.choose(size, original, size, size.resetSelected(List.of("health"))) != HudEditor.Reset.SIZE
                || HudEditor.Reset.choose(position, position, original, original) != HudEditor.Reset.POSITION
                || HudEditor.Reset.choose(multiple, original, multiple, multiple.resetSelected(List.of("health", "food"))) != HudEditor.Reset.SIZE
                || HudEditor.Reset.choose(both, position, size, original) != HudEditor.Reset.OPTIONS
                || HudEditor.Reset.choose(hidden, hidden, hidden, original) != HudEditor.Reset.OPTIONS
                || HudEditor.Reset.choose(hiddenSize, hidden, hiddenSize, original) != HudEditor.Reset.OPTIONS) {
            throw new AssertionError("Reset must only skip the menu for equivalent size or position changes");
        }
    }

    private static HudRule linked(Link link, String parent) {
        return new HudRule(HudRule.Anchor.NATIVE, 0, 0, 1, false, link, parent);
    }

    private static void expect(HudLayout layout, List<String> previous, List<String> hits, String... expected) {
        List<String> actual = List.copyOf(HudCanvas.marqueeSelection(layout, previous, new LinkedHashSet<>(hits)));
        if (!List.of(expected).equals(actual)) {
            throw new AssertionError("Expected " + List.of(expected) + ", got " + actual);
        }
    }
}
