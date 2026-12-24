package net.zhaiji.shardui.client.hud;

import net.zhaiji.shardui.client.hud.HudLayers.Origin;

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
        check(state.origin() == Origin.PROVIDED && state.source() == right && state.live() == icon);
        check(state.prepare(left, null) == left);
        check(state.origin() == Origin.PROVIDED && state.source() == left);
        state.preview(icon);
        check(state.origin() == Origin.PROVIDED && state.previewSource() == left && state.previewing());
        state.preview(null);
        state.prepare(null, right);
        check(!state.previewing() && state.origin() == Origin.FALLBACK && state.live() == null);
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
        check(vanilla.prepare(null, null) == left && vanilla.origin() == Origin.PRESET);
        vanilla.preview(right);
        check(vanilla.previewing() && vanilla.origin() == Origin.PRESET && vanilla.previewSource() == left);
        vanilla.measured(icon);
        vanilla.measured(right);
        check(!vanilla.previewing() && vanilla.live().equals(icon.union(right)) && vanilla.origin() == Origin.LIVE);
        check(!HudLayerBounds.onScreen(-5, 2, 0, 3, 100, 100));
        check(!HudLayerBounds.onScreen(100, 2, 104, 3, 100, 100));
        check(!HudLayerBounds.onScreen(5, -4, 8, 0, 100, 100));
        check(!HudLayerBounds.onScreen(5, 100, 8, 103, 100, 100));
        check(HudLayerBounds.onScreen(-5, -2, 1, 1, 100, 100));
        check(vanilla.capture(left) == left && vanilla.capture(right).equals(left.union(right)));
        vanilla.prepare(null, null);
        check(vanilla.capture(right) == right && vanilla.origin() == Origin.PRESET);
        System.out.println("ShardUI: HUD live, authoritative, fallback, history, screen intersection and isolated preview bounds passed");
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
