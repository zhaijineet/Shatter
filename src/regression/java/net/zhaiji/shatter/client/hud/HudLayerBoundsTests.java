package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudLayers.Origin;

public final class HudLayerBoundsTests {
    private HudLayerBoundsTests() {}

    public static void run() {
        HudBox left = new HudBox(20, 240, 42, 262);
        HudBox right = new HudBox(300, 240, 322, 262);
        HudBox icon = new HudBox(306, 243, 316, 259);
        HudLayerBounds state = new HudLayerBounds(null);
        check(state.prepare(null, null) == null && state.origin() == Origin.UNKNOWN);
        state.preview(left);
        check(state.origin() == Origin.PREVIEW && state.previewSource() == left);
        check(state.prepare(null, null) == null && state.previewSource() == left);
        state.preview(null);
        check(state.source() == null && state.origin() == Origin.UNKNOWN);
        check(state.prepare(right, left) == right && state.trusted());
        state.measured(icon);
        check(state.origin() == Origin.LIVE && state.source() == right);
        check(state.prepare(left, null) == left);
        check(state.origin() == Origin.PROVIDED && state.source() == left);
        state.preview(icon);
        check(state.origin() == Origin.PREVIEW && state.previewSource() == left);
        state.preview(null);
        state.prepare(null, right);
        state.measured(icon);
        check(state.source() == icon && !state.trusted());
        check(state.prepare(null, left) == icon && state.source() == left);
        check(state.prepare(null, right) == right && state.source() == right);
        check(state.prepare(null, null) == icon && state.origin() == Origin.HISTORY);
        state.preview(left);
        check(state.previewSource() == left && state.source() == icon);
        state.measured(right);
        check(state.origin() == Origin.LIVE && state.previewSource() == right);
        HudLayerBounds vanilla = new HudLayerBounds(left);
        check(vanilla.prepare(right, null) == right);
        check(vanilla.prepare(null, null) == left && vanilla.origin() == Origin.PROVIDED);
        System.out.println("Shatter: HUD live, authoritative, fallback, history and isolated preview bounds passed");
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
