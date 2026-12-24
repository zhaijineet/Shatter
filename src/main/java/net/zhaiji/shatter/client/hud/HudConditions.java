package net.zhaiji.shatter.client.hud;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.regex.Pattern;

public final class HudConditions {
    private static final Pattern DIMENSION_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private String pending;
    private int ticks;

    HudConditions() {}

    public enum Type { SURVIVAL, CREATIVE, ADVENTURE, SPECTATOR, RIDING, WATER, DIMENSION }

    public static boolean validDimension(@Nullable String dimension) {
        return dimension != null && dimension.length() <= 256 && DIMENSION_ID.matcher(dimension).matches();
    }

    public record Rule(String profileId, Type type, String dimension, boolean enabled) {
        public Rule {
            HudProfile.checkId(profileId);
            if (type == null || (type == Type.DIMENSION ? !validDimension(dimension) : !"".equals(dimension))) {
                throw new IllegalArgumentException("Invalid HUD condition");
            }
        }
    }

    static String choose(List<Rule> rules, String fallback, Type mode, boolean riding, boolean water, String dimension) {
        Rule rule = match(rules, mode, riding, water, dimension);
        return rule == null ? fallback : rule.profileId();
    }

    @Nullable
    static Rule match(List<Rule> rules, Type mode, boolean riding, boolean water, String dimension) {
        if (mode == null) {
            return null;
        }
        for (int index = 0; index < rules.size(); index++) {
            Rule rule = rules.get(index);
            if (!rule.enabled) {
                continue;
            }
            boolean matches = switch (rule.type) {
                case RIDING -> riding;
                case WATER -> water;
                case DIMENSION -> rule.dimension.equals(dimension);
                default -> rule.type == mode;
            };
            if (matches) {
                return rule;
            }
        }
        return null;
    }

    boolean ready(String current, String target, int debounce) {
        if (current.equals(target)) {
            reset();
            return false;
        }
        if (!target.equals(pending)) {
            pending = target;
            ticks = 0;
        }
        if (++ticks < debounce) {
            return false;
        }
        reset();
        return true;
    }

    void reset() {
        pending = null;
        ticks = 0;
    }
}
