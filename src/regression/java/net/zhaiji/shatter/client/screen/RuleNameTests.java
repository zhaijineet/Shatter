package net.zhaiji.shatter.client.screen;

import java.util.List;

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
    }

    private static void expect(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
