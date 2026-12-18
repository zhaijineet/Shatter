package net.zhaiji.shatter.client.scale;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class RuleSet {
    private static final String IDENTIFIER = "\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*";
    private static final Pattern KEY = Pattern.compile("(?:package:)?" + IDENTIFIER + "(?:\\." + IDENTIFIER + ")*+|mod:[a-z][a-z0-9_]{1,63}");

    private final Map<String, ScaleValue> overrides;

    RuleSet(List<? extends String> entries) {
        Map<String, ScaleValue> overrides = new HashMap<>();
        for (String entry : entries) {
            Rule rule = parse(entry);
            if (rule != null) {
                overrides.putIfAbsent(rule.key(), rule.value());
            }
        }
        this.overrides = Map.copyOf(overrides);
    }

    ScaleValue override(String key) {
        return overrides.get(key);
    }

    String match(ScreenIdentity screen, String after) {
        return screen.match(overrides, after);
    }

    List<String> targets(ScreenIdentity screen) {
        return screen.candidates().stream()
                .filter(key -> screen.targets().contains(key) || overrides.containsKey(key))
                .toList();
    }

    static List<String> edit(List<? extends String> entries, String key, Double multiplier) {
        return edit(entries, Collections.singletonMap(key, multiplier == null ? null : new ScaleValue(multiplier)));
    }

    static List<String> edit(List<? extends String> entries, Map<String, ScaleValue> changes) {
        List<String> updated = new ArrayList<>();
        for (String entry : entries) {
            Rule rule = parse(entry);
            if (rule == null || !changes.containsKey(rule.key())) {
                updated.add(entry);
            }
        }
        changes.forEach((key, value) -> {
            if (!validKey(key) || value != null && value.global() && key.startsWith("mod:")) {
                throw new IllegalArgumentException("Invalid screen scale: " + key + "=" + value);
            }
            if (value != null) {
                updated.add(key + "=" + value.serialized());
            }
        });
        return updated;
    }

    static boolean validMultiplier(double multiplier) {
        return multiplier >= 0.25 && multiplier <= 4.0;
    }

    static boolean validKey(String key) {
        return !ScreenIdentity.global(key) && KEY.matcher(key).matches();
    }

    private static Rule parse(String entry) {
        int separator = entry == null ? -1 : entry.indexOf('=');
        if (separator <= 0) {
            return null;
        }
        String key = entry.substring(0, separator).trim();
        if (!validKey(key)) {
            return null;
        }
        String value = entry.substring(separator + 1).trim();
        if (value.equals("global") && !key.startsWith("mod:")) {
            return new Rule(key, ScaleValue.GLOBAL);
        }
        try {
            double multiplier = Double.parseDouble(value);
            return validMultiplier(multiplier) ? new Rule(key, new ScaleValue(multiplier)) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private record Rule(String key, ScaleValue value) {
    }
}
