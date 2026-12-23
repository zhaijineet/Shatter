package net.zhaiji.shatter.client.screen;

import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Set;

public final class RuleNameTests {
    private RuleNameTests() {}

    public static void run() {
        List<String> chain = List.of("example.Inventory", "first.machine.BaseScreen", "second.machine.BaseScreen",
                "example.common.BaseScreen", "net.minecraft.client.gui.screens.Screen", "package:example.Screen", "mod:example", "gui");
        expect("Screen", RuleNames.parent(chain, chain.get(4)));
        expect("first.machine.BaseScreen", RuleNames.parent(chain, chain.get(1)));
        expect("second.machine.BaseScreen", RuleNames.parent(chain, chain.get(2)));
        expect("common.BaseScreen", RuleNames.parent(chain, chain.get(3)));
        List<String> shared = List.of("example.current.Screen", "common.Screen", "example.common.Screen", "gui");
        expect("common.Screen", RuleNames.parent(shared, shared.get(1)));
        expect("example.common.Screen", RuleNames.parent(shared, shared.get(2)));

        String path = "net.minecraft.client.gui.screens.inventory";
        expect(0, RuleNames.packageBreak(path, path.length(), String::length));
        expect("net.minecraft.client.", path.substring(0, RuleNames.packageBreak(path, 22, String::length)));
        expect("net.minecraft.", path.substring(0, RuleNames.packageBreak(path, 28, value -> value.length() * 2)));
        expect(4, RuleNames.packageBreak(path, 2, String::length));
        expect(0, RuleNames.packageBreak("singleLongSegment", 5, String::length));
        expect("net.minecraft.\nclient.gui.\nscreens.\ninventory", RuleNames.wrappedPath(path, 14, String::length));
        expect("example.\nVeryLongClass", RuleNames.wrappedPath("example.VeryLongClass", 9, String::length));
        dimensions();
    }

    private static void dimensions() {
        expect("Dark World", HudNames.fallback("example:regions/dark_-world"));
        expect("Health Bar", HudNames.fallback("example:health_bar"));
        expect("example:---", HudNames.fallback("example:---"));
        expect("shatter.profiles.dimension.overworld", HudNames.dimensionKey("minecraft:overworld", key -> false));
        expect("shatter.profiles.dimension.overworld", HudNames.dimensionKey("minecraft:overworld", key -> key.startsWith("dimension.")));
        expect("shatter.profiles.dimension.nether", HudNames.dimensionKey("minecraft:the_nether", key -> key.startsWith("dimension.")));
        expect("shatter.profiles.dimension.end", HudNames.dimensionKey("minecraft:the_end", key -> key.startsWith("dimension.")));
        String key = "dimension.mod_a.dark_world";
        expect("shatter.profiles." + key, HudNames.dimensionKey("mod_a:dark_world", candidate -> true));
        expect(key, HudNames.dimensionKey("mod_a:dark_world", candidate -> candidate.startsWith("dimension.")));
        expect(key + ".name", HudNames.dimensionKey("mod_a:dark_world", candidate -> candidate.endsWith(".name")));

        var names = HudNames.dimensions(Set.of("mod_b:dark-world", "mod_a:dark_world", "pack:space"),
                List.of("mod_a:dark_world", "missing:sky_islands", "missing:sky_islands"), candidate -> false);
        expect(List.of("mod_a:dark_world", "mod_b:dark-world", "pack:space", "missing:sky_islands"), List.copyOf(names.keySet()));
        expect(Component.translatable("shatter.profiles.dimension_source", Component.literal("Dark World"), "Mod A"), names.get("mod_a:dark_world"));
        expect(Component.translatable("shatter.profiles.dimension_source", Component.literal("Dark World"), "Mod B"), names.get("mod_b:dark-world"));
        expect(Component.literal("Space"), names.get("pack:space"));
        expect(Component.translatable("shatter.profiles.dimension_unavailable", Component.literal("Sky Islands")), names.get("missing:sky_islands"));

        Set<String> similar = Set.of("mod_a:one/cloud", "mod_a:two/cloud", "mod-a:cloud");
        var duplicates = HudNames.dimensions(similar, List.of(), candidate -> false);
        for (String id : similar) {
            expect(Component.translatable("shatter.profiles.dimension_source", Component.literal("Cloud"), id), duplicates.get(id));
        }
    }

    private static void expect(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
