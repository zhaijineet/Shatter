package net.zhaiji.shatter.client.screen;

import java.util.List;
import java.util.function.ToIntFunction;

final class RuleNames {
    private RuleNames() {}

    static String parent(List<String> targets, String key) {
        int start = key.lastIndexOf('.') + 1;
        String name = key.substring(start);
        for (int index = 1; index < targets.size() && start > 0; index++) {
            String other = targets.get(index);
            if (other.equals(key) || other.contains(":")) {
                continue;
            }
            while (start > 0 && (other.equals(name) || other.endsWith("." + name))) {
                start = key.lastIndexOf('.', start - 2) + 1;
                name = key.substring(start);
            }
        }
        return name;
    }

    static String wrappedPath(String path, int available, ToIntFunction<String> width) {
        StringBuilder lines = new StringBuilder();
        int split;
        while ((split = packageBreak(path, available, width)) > 0) {
            lines.append(path, 0, split).append('\n');
            path = path.substring(split);
        }
        return lines.append(path).toString();
    }

    static int packageBreak(String path, int available, ToIntFunction<String> width) {
        if (width.applyAsInt(path) <= available) {
            return 0;
        }
        int split = 0;
        for (int dot = path.indexOf('.'); dot >= 0; dot = path.indexOf('.', dot + 1)) {
            if (width.applyAsInt(path.substring(0, dot + 1)) > available) {
                return split == 0 ? dot + 1 : split;
            }
            split = dot + 1;
        }
        return split;
    }
}
