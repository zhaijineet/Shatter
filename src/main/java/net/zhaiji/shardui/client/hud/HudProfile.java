package net.zhaiji.shardui.client.hud;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

public record HudProfile(String id, String name, HudLayout layout, double multiplier) {
    public static final double DEFAULT_MULTIPLIER = 1.0;
    private static final Pattern INVALID_NAME = Pattern.compile("[\\p{Cc}\\p{Cs}\\p{Zl}\\p{Zp}§]");

    public HudProfile {
        checkId(id);
        name = checkedName(name);
        Objects.requireNonNull(layout);
        checkMultiplier(multiplier);
    }

    static String checkedName(String name) {
        if (name == null || INVALID_NAME.matcher(name).find()) {
            throw new IllegalArgumentException("Invalid HUD profile name");
        }
        name = name.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 32) {
            throw new IllegalArgumentException("Invalid HUD profile name");
        }
        return name;
    }

    static void checkMultiplier(double multiplier) {
        if (!(multiplier >= 0.25 && multiplier <= 4)) {
            throw new IllegalArgumentException("Invalid HUD profile multiplier");
        }
    }

    static void checkId(String id) {
        if (id == null || !UUID.fromString(id).toString().equals(id)) {
            throw new IllegalArgumentException("Invalid HUD profile ID");
        }
    }
}
