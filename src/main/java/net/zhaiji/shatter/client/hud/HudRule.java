package net.zhaiji.shatter.client.hud;

import java.util.Map;

public record HudRule(Anchor anchor, double offsetX, double offsetY, double scale, boolean locked, Link link, String parent) {
    public enum Anchor {
        NATIVE(0.5, 0.5), TOP_LEFT(0, 0), TOP(0.5, 0), TOP_RIGHT(1, 0), LEFT(0, 0.5), CENTER(0.5, 0.5),
        RIGHT(1, 0.5), BOTTOM_LEFT(0, 1), BOTTOM(0.5, 1), BOTTOM_RIGHT(1, 1);

        final double horizontal;
        final double vertical;

        Anchor(double horizontal, double vertical) {
            this.horizontal = horizontal;
            this.vertical = vertical;
        }
    }

    public enum Link { NONE, GROUP, FOLLOW, OVERLAY }

    static final int MAX_OFFSET = 65536;
    public static final HudRule DEFAULT = new HudRule(Anchor.NATIVE, 0, 0, 1, false, Link.NONE, "");
    private static final HudRule FOOD = overlay("minecraft:food_level");
    private static final Map<String, HudRule> OVERLAYS = Map.of(
            "appleskin:saturation_level", FOOD, "appleskin:hunger_restored", FOOD,
            "appleskin:exhaustion_level", FOOD, "appleskin:health_restored", overlay("minecraft:player_health"));

    private static HudRule overlay(String parent) {
        return new HudRule(Anchor.NATIVE, 0, 0, 1, false, Link.OVERLAY, parent);
    }

    public static HudRule initial(String id) {
        return OVERLAYS.getOrDefault(id, DEFAULT);
    }

    boolean sharesAdjustment() {
        return link == Link.GROUP || link == Link.OVERLAY;
    }

    public HudRule offset(double horizontal, double vertical) {
        return new HudRule(anchor, limit(horizontal), limit(vertical), scale, locked, link, parent);
    }

    private static double limit(double value) {
        if (!Double.isFinite(value) || Math.abs(value) < 1.0E-9) {
            return 0;
        }
        double rounded = Math.rint(value * 1000) / 1000;
        return Math.clamp(Math.abs(rounded - value) < 1.0E-9 ? rounded : value, -MAX_OFFSET, MAX_OFFSET);
    }

    public HudRule scale(double multiplier) {
        if (!Double.isFinite(multiplier)) {
            return this;
        }
        double value = link == Link.GROUP ? Math.clamp(multiplier, 0.0625, 16.0) : Math.clamp(multiplier, 0.25, 4.0);
        return new HudRule(anchor, offsetX, offsetY, value, locked, link, parent);
    }

    public HudRule locked(boolean value) {
        return new HudRule(anchor, offsetX, offsetY, scale, value, link, parent);
    }
}
