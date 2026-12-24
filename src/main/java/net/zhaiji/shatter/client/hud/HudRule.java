package net.zhaiji.shatter.client.hud;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

public record HudRule(Anchor anchor, double offsetX, double offsetY, double scale, double opacity, boolean locked, Link link, String parent) {
    public enum Anchor {
        NATIVE(0.5, 0.5), TOP_LEFT(0, 0), TOP(0.5, 0), TOP_RIGHT(1, 0), LEFT(0, 0.5), CENTER(0.5, 0.5),
        RIGHT(1, 0.5), BOTTOM_LEFT(0, 1), BOTTOM(0.5, 1), BOTTOM_RIGHT(1, 1);

        final double horizontal;
        final double vertical;

        Anchor(double horizontal, double vertical) {
            this.horizontal = horizontal;
            this.vertical = vertical;
        }

        public double horizontal() {
            return horizontal;
        }

        public double vertical() {
            return vertical;
        }
    }

    public enum Link { NONE, GROUP, FOLLOW, FULL }

    static final int MAX_OFFSET = 65536;
    public static final HudRule DEFAULT = new HudRule(Anchor.NATIVE, 0, 0, 1, false, Link.NONE, "");
    private static volatile HudBindings defaults = new HudBindings(Map.of());

    public HudRule(Anchor anchor, double offsetX, double offsetY, double scale, boolean locked, Link link, String parent) {
        this(anchor, offsetX, offsetY, scale, 1, locked, link, parent);
    }

    public HudRule opacity(double value) {
        return Double.isFinite(value) ? new HudRule(anchor, offsetX, offsetY, scale, Math.clamp(value, 0.01, 1), locked, link, parent) : this;
    }

    public static void installDefaults(Map<String, HudRule> defaults) {
        HudRule.defaults = new HudBindings(defaults);
    }

    public static void installDefaults(Map<String, HudRule> defaults, Collection<String> available) {
        HudRule.defaults = new HudBindings(defaults, Set.copyOf(available));
    }

    static HudBindings defaults() {
        return defaults;
    }

    public static HudRule initial(String id) {
        return defaults.rule(id);
    }

    boolean sharesAdjustment() {
        return link == Link.GROUP || link == Link.FULL;
    }

    public HudRule offset(double horizontal, double vertical) {
        return new HudRule(anchor, limit(horizontal), limit(vertical), scale, opacity, locked, link, parent);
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
        double value = sharesAdjustment() ? Math.clamp(multiplier, 0.0625, 16.0) : Math.clamp(multiplier, 0.25, 4.0);
        return new HudRule(anchor, offsetX, offsetY, value, opacity, locked, link, parent);
    }

    public HudRule locked(boolean value) {
        return new HudRule(anchor, offsetX, offsetY, scale, opacity, value, link, parent);
    }
}
