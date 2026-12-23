package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudProfiles.Effect;
import net.zhaiji.shatter.client.hud.HudTransition.Appearance;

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
        check(reproject(fading, 2, null, current).equals(new Appearance(new HudTransform(2, 0, 0), 0.5)));
        System.out.println("Shatter: HUD transition endpoints, unchanged layers, visibility, interruptions and screen projection passed");
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
