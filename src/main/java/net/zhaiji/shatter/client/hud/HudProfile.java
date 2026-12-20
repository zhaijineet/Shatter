package net.zhaiji.shatter.client.hud;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

public record HudProfile(String id, String name, HudLayout layout, Double multiplier) {
    private static final Pattern INVALID_NAME = Pattern.compile("[\\p{Cc}\\p{Cs}\\p{Zl}\\p{Zp}§]");

    public HudProfile {
        checkId(id);
        if (name == null || INVALID_NAME.matcher(name).find()) {
            throw new IllegalArgumentException("Invalid HUD profile name");
        }
        name = name.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 32) {
            throw new IllegalArgumentException("Invalid HUD profile name");
        }
        Objects.requireNonNull(layout);
        if (multiplier != null && !(multiplier >= 0.25 && multiplier <= 4)) {
            throw new IllegalArgumentException("Invalid HUD profile multiplier");
        }
    }

    static void checkId(String id) {
        if (id == null || !UUID.fromString(id).toString().equals(id)) {
            throw new IllegalArgumentException("Invalid HUD profile ID");
        }
    }
}
