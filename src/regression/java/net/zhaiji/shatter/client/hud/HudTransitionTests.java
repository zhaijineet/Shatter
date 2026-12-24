package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudProfiles.Effect;
import net.zhaiji.shatter.client.hud.HudTransition.Appearance;
import net.zhaiji.shatter.client.scale.GuiMetrics;

import java.util.Map;
import java.util.UUID;

import static net.zhaiji.shatter.client.hud.HudTransition.interpolate;
import static net.zhaiji.shatter.client.hud.HudTransition.reproject;

public final class HudTransitionTests {
    private HudTransitionTests() {}

    public static void run() {
        Appearance start = new Appearance(HudTransform.IDENTITY, 1);
        Appearance end = new Appearance(new HudTransform(2, 80, -40), 1);
        Appearance hidden = new Appearance(end.transform(), 0);
        check(interpolate(Effect.NONE, 0, start, end) == end);
        check(interpolate(Effect.SMOOTH, -0.1, start, end) == start);
        check(interpolate(Effect.FADE, 1.1, start, end) == end);
        check(interpolate(Effect.FADE, 0.5, start, start).equals(start));
        check(interpolate(Effect.FADE, 0.25, start, end).equals(new Appearance(start.transform(), 0.5)));
        check(interpolate(Effect.FADE, 0.5, start, end).opacity() == 0);
        check(interpolate(Effect.FADE, 0.75, start, end).equals(new Appearance(end.transform(), 0.5)));
        check(interpolate(Effect.FADE, 0.25, start, hidden).equals(new Appearance(start.transform(), 0.75)));
        check(interpolate(Effect.SMOOTH, 0.25, hidden, start).equals(new Appearance(start.transform(), 0.15625)));
        check(interpolate(Effect.SMOOTH, 0.25, start, end).equals(new Appearance(new HudTransform(1.15625, 12.5, -6.25), 1)));

        Appearance moving = interpolate(Effect.SMOOTH, 0.5, start, end);
        check(interpolate(Effect.SMOOTH, 0, moving, start).equals(moving));
        check(interpolate(Effect.SMOOTH, 0.5, moving, start).equals(new Appearance(new HudTransform(1.25, 20, -10), 1)));
        Appearance fading = interpolate(Effect.FADE, 0.25, start, end);
        check(interpolate(Effect.FADE, 0, fading, start).equals(fading));
        check(interpolate(Effect.FADE, 0.5, fading, start).equals(new Appearance(start.transform(), 0.75)));
        check(interpolate(Effect.FADE, 0.25, fading, end).equals(new Appearance(start.transform(), 0.25)));

        HudBox original = new HudBox(229, 321, 310, 330);
        HudBox current = new HudBox(69, 141, 150, 150);
        HudLayerBounds bar = new HudLayerBounds(original);
        bar.measured(new HudBox(285, 321, 310, 330));
        check(bar.projectionAnchor() == original && bar.source() != original);
        HudLayerBounds overlay = new HudLayerBounds(null);
        overlay.prepare(null, current);
        overlay.measured(new HudBox(80, 141, 93, 150));
        check(overlay.projectionAnchor() == current);
        Appearance projected = reproject(moving, 1.5 / 3, bar.projectionAnchor(), overlay.projectionAnchor());
        for (int offset : new int[]{0, 5, 81}) {
            double horizontal = moving.transform().horizontal(original.left() + offset) * 1.5;
            double vertical = moving.transform().vertical(original.top() + offset) * 1.5;
            check(projected.transform().horizontal(current.left() + offset) * 3 == horizontal);
            check(projected.transform().vertical(current.top() + offset) * 3 == vertical);
        }
        Appearance halfway = interpolate(Effect.SMOOTH, 0.5, projected, start);
        double pixel = halfway.transform().horizontal(current.centerX()) * 3;
        check(pixel == (moving.transform().horizontal(original.centerX()) * 1.5 + current.centerX() * 3) / 2);
        check(interpolate(Effect.FADE, 0.5, projected, projected).opacity() == 1);
        check(reproject(projected, 2, current, original).equals(moving));
        automaticBounds(Effect.SMOOTH);
        automaticBounds(Effect.FADE);
        parentAnchor();
        opacity();
        System.out.println("Shatter: HUD transition endpoints, unchanged layers, visibility, interruptions and screen projection passed");
    }

    private static void opacity() {
        String id = "test:opacity";
        GuiMetrics metrics = new GuiMetrics(1280, 720, 2);
        HudLayout source = HudLayout.DEFAULT.update(Map.of(id, HudRule.DEFAULT.opacity(0.8)));
        HudLayout target = HudLayout.DEFAULT.update(Map.of(id, HudRule.DEFAULT.opacity(0.3)));
        HudProfile first = new HudProfile(new UUID(0, 1).toString(), "First", source, 1);
        HudProfile second = new HudProfile(new UUID(0, 2).toString(), "Second", target, 1);
        HudTransition transition = new HudTransition(null, first, second, metrics, Effect.SMOOTH, 1000, null);
        check(transition.advance(0) && transition.advance(500));
        Appearance middle = transition.appearance(id, HudTransform.IDENTITY, Map.of(), Map.of());
        check(middle.opacity() == 0.55);
        HudTransition reverse = new HudTransition(null, second, first, metrics, Effect.SMOOTH, 1000, transition);
        check(reverse.advance(500) && reverse.appearance(id, HudTransform.IDENTITY, Map.of(), Map.of()).equals(middle));
        Appearance moved = new Appearance(new HudTransform(2, 5, 0), 0.3);
        check(interpolate(Effect.FADE, 0.25, middle, moved).opacity() == 0.275);
        check(interpolate(Effect.FADE, 0.75, middle, moved).opacity() == 0.15);
    }

    private static void automaticBounds(Effect effect) {
        String right = "test:right";
        String moving = "test:moving";
        HudLayout layout = HudLayout.DEFAULT.update(Map.of(moving, HudRule.DEFAULT.offset(75, -24).scale(1.75)));
        HudProfile source = new HudProfile(new UUID(0, 1).toString(), "Source", HudLayout.DEFAULT, 1);
        HudProfile target = new HudProfile(new UUID(0, 2).toString(), "Target", layout, 2);
        GuiMetrics small = new GuiMetrics(1920, 1080, 2);
        GuiMetrics large = new GuiMetrics(1920, 1080, 4);
        HudTransition transition = new HudTransition(null, source, target, large, effect, 1000, null);
        Appearance original = new Appearance(HudTransform.IDENTITY, 1);
        check(transition.advance(0) && transition.metrics().equals(small));
        Map<String, HudLayerBounds> states = Map.of(right, new HudLayerBounds(null), moving, new HudLayerBounds(null));
        check(transition.appearance(right, HudTransform.IDENTITY, Map.of(), states).equals(original));
        check(transition.appearance(moving, HudTransform.IDENTITY, Map.of(), states).equals(original));
        states.get(right).measured(new HudBox(940, 30, 960, 40));
        states.get(moving).measured(new HudBox(24, 80, 48, 92));
        transition.finish(states);

        states = Map.of(right, new HudLayerBounds(null), moving, new HudLayerBounds(null));
        check(transition.advance(250) && transition.metrics().equals(large));
        check(transition.appearance(right, HudTransform.IDENTITY, Map.of(), states).equals(original));
        HudTransform first = layout.transform(moving, Map.of(), large.width(), large.height());
        check(transition.appearance(moving, first, Map.of(), states).equals(interpolate(effect, 0.25, original, new Appearance(first, 1))));
        states.get(right).measured(new HudBox(460, 30, 480, 40));
        states.get(moving).measured(new HudBox(24, 80, 48, 92));
        transition.finish(states);

        Map<String, HudBox> bounds = Map.of(right, states.get(right).prepare(null, null), moving, states.get(moving).prepare(null, null));
        check(transition.advance(375));
        check(transition.appearance(right, HudTransform.IDENTITY, bounds, states).equals(original));
        HudTransform measured = layout.transform(moving, bounds, large.width(), large.height());
        Appearance turning = transition.appearance(moving, measured, bounds, states);
        check(turning.equals(interpolate(effect, 0.375, original, new Appearance(measured, 1))));
        HudTransition reverse = new HudTransition(null, target, source, small, effect, 1000, transition);
        check(reverse.advance(375) && reverse.metrics().equals(large));
        check(reverse.appearance(moving, measured, bounds, states).equals(turning));
        HudTransition again = new HudTransition(null, source, target, large, effect, 1000, reverse);
        check(again.advance(375) && again.appearance(moving, measured, bounds, states).equals(turning));
    }

    private static void parentAnchor() {
        String child = "test:child";
        String parent = "test:parent";
        HudRule follow = new HudRule(HudRule.Anchor.NATIVE, 0, 0, 1, false, HudRule.Link.FULL, parent);
        HudLayout layout = HudLayout.DEFAULT.update(Map.of(child, follow));
        HudProfile source = new HudProfile(new UUID(0, 1).toString(), "Source", layout, 1);
        HudProfile target = new HudProfile(new UUID(0, 2).toString(), "Target", layout, 2);
        HudTransition transition = new HudTransition(null, source, target, new GuiMetrics(1920, 1080, 4), Effect.SMOOTH, 1000, null);
        HudBox original = new HudBox(940, 20, 960, 40);
        HudBox current = new HudBox(460, 20, 480, 40);
        check(transition.advance(0));
        transition.finish(Map.of(parent, new HudLayerBounds(original), child, new HudLayerBounds(original)));
        Map<String, HudLayerBounds> states = Map.of(parent, new HudLayerBounds(current), child, new HudLayerBounds(null));
        Appearance end = new Appearance(HudTransform.IDENTITY, 1);
        Appearance start = reproject(end, 0.5, original, current);
        check(transition.advance(250));
        check(transition.appearance(child, end.transform(), Map.of(), states).equals(interpolate(Effect.SMOOTH, 0.25, start, end)));
        states.get(child).measured(new HudBox(440, 20, 460, 40));
        check(transition.advance(500));
        check(transition.appearance(child, end.transform(), Map.of(), states).equals(interpolate(Effect.SMOOTH, 0.5, start, end)));
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
