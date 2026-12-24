package net.zhaiji.shatter.client.screen;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class HudNames {
    private HudNames() {}

    static String fallback(String id) {
        int start = Math.max(id.indexOf(':'), id.lastIndexOf('/')) + 1;
        StringBuilder name = new StringBuilder();
        for (String word : id.substring(start).split("[_-]+")) {
            if (!word.isEmpty()) {
                if (!name.isEmpty()) {
                    name.append(' ');
                }
                name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return name.isEmpty() ? id : name.toString();
    }

    static Map<String, Component> dimensions(Set<String> available, Collection<String> retained) {
        return dimensions(available, retained, Language.getInstance()::has);
    }

    static Map<String, Component> dimensions(Set<String> available, Collection<String> retained, Predicate<String> translated) {
        Map<String, Component> names = new LinkedHashMap<>();
        available.stream().sorted().forEach(id -> names.put(id, dimension(id, translated)));
        retained.forEach(id -> names.computeIfAbsent(id, key -> dimension(key, translated)));
        record Source(String label, String origin) {}
        Map<String, Integer> counts = new HashMap<>();
        Map<Source, Integer> sources = new HashMap<>();
        names.forEach((id, name) -> {
            String label = name.getString();
            counts.merge(label, 1, Integer::sum);
            sources.merge(new Source(label, origin(id)), 1, Integer::sum);
        });
        names.replaceAll((id, name) -> {
            String label = name.getString();
            if (counts.get(label) > 1) {
                String origin = origin(id);
                String source = sources.get(new Source(label, origin)) > 1 ? id : origin;
                name = Component.translatable("shatter.profiles.dimension_source", name, source);
            }
            return available.contains(id) ? name : Component.translatable("shatter.profiles.dimension_unavailable", name);
        });
        return names;
    }

    private static String origin(String id) {
        return fallback(id.substring(0, id.indexOf(':')));
    }

    private static Component dimension(String id, Predicate<String> translated) {
        String key = dimensionKey(id, translated);
        return key == null ? Component.literal(fallback(id)) : Component.translatable(key);
    }

    @Nullable
    static String dimensionKey(String id, Predicate<String> translated) {
        String key = "dimension." + id.replace(':', '.');
        if (translated.test("shatter.profiles." + key)) {
            return "shatter.profiles." + key;
        }
        return switch (id) {
            case "minecraft:overworld" -> "shatter.profiles.dimension.overworld";
            case "minecraft:the_nether" -> "shatter.profiles.dimension.nether";
            case "minecraft:the_end" -> "shatter.profiles.dimension.end";
            default -> {
                if (translated.test(key)) {
                    yield key;
                }
                yield translated.test(key + ".name") ? key + ".name" : null;
            }
        };
    }
}
