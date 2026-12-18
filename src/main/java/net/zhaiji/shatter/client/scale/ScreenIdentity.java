package net.zhaiji.shatter.client.scale;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

record ScreenIdentity(List<String> targets, List<String> candidates, String fallback) {
    static final ScreenIdentity HUD = new ScreenIdentity(List.of("hud"), List.of("hud"), "hud");
    static final ScreenIdentity GUI = new ScreenIdentity(List.of("gui"), List.of("gui"), "gui");

    static boolean global(String key) {
        return "gui".equals(key) || "hud".equals(key);
    }

    String match(Map<String, ScaleValue> values, String after) {
        int start = 0;
        if (after != null) {
            if (global(after)) {
                return after;
            }
            start = candidates.indexOf(after) + 1;
            if (start == 0) {
                return fallback;
            }
        }
        if (!values.isEmpty()) {
            for (int index = start; index < candidates.size(); index++) {
                String key = candidates.get(index);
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

        int classCount = targets.size();
        String packageName = screenClass.getPackageName();
        for (int end = packageName.length(); end > 0; end = packageName.lastIndexOf('.', end - 1)) {
            targets.add("package:" + packageName.substring(0, end));
        }
        if (modId != null && RuleSet.validKey("mod:" + modId)) {
            targets.add("mod:" + modId);
        }
        String fallback = chat ? "hud" : "gui";
        targets.add(fallback);
        // 旧版允许手写Screen以上的父类规则，保留匹配但不在编辑器中推荐Object。
        List<String> candidates = new ArrayList<>(targets.subList(0, classCount));
        for (Class<?> current = baseClass.getSuperclass(); current != null; current = current.getSuperclass()) {
            if (RuleSet.validKey(current.getName())) {
                candidates.add(current.getName());
            }
        }
        candidates.addAll(targets.subList(classCount, targets.size()));
        return new ScreenIdentity(List.copyOf(targets), List.copyOf(candidates), fallback);
    }
}
