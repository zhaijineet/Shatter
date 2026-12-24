package net.zhaiji.shardui.client.scale;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

record ScreenIdentity(List<String> targets, String fallback) {
    static final ScreenIdentity HUD = new ScreenIdentity(List.of("hud"), "hud");
    static final ScreenIdentity GUI = new ScreenIdentity(List.of("gui"), "gui");

    static boolean global(String key) {
        return "gui".equals(key) || "hud".equals(key);
    }

    String match(Map<String, ScaleValue> values, String after) {
        int start = 0;
        if (after != null) {
            if (global(after)) {
                return after;
            }
            start = targets.indexOf(after) + 1;
            if (start == 0) {
                return fallback;
            }
        }
        if (!values.isEmpty()) {
            for (int index = start; index < targets.size(); index++) {
                String key = targets.get(index);
                if (values.containsKey(key)) {
                    return key;
                }
            }
        }
        return fallback;
    }

    static ScreenIdentity of(Class<?> screenClass, Class<?> baseClass, String modId, boolean chat) {
        List<String> targets = new ArrayList<>();
        for (Class<?> current = screenClass; current != null && baseClass.isAssignableFrom(current); current = current.getSuperclass()) {
            if (RuleSet.validKey(current.getName())) {
                targets.add(current.getName());
            }
        }

        String packageName = screenClass.getPackageName();
        for (int end = packageName.length(); end > 0; end = packageName.lastIndexOf('.', end - 1)) {
            targets.add("package:" + packageName.substring(0, end));
        }
        if (modId != null && RuleSet.validKey("mod:" + modId)) {
            targets.add("mod:" + modId);
        }
        String fallback = chat ? "hud" : "gui";
        targets.add(fallback);
        return new ScreenIdentity(List.copyOf(targets), fallback);
    }
}
