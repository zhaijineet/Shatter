package net.zhaiji.shardui.client.hud;

import java.util.List;

public final class HudSearchTests {
    private HudSearchTests() {}

    public static void run() {
        for (String query : List.of("", "  \t　")) {
            if (!HudSearch.parse(query).empty()) {
                throw new AssertionError("Expected an empty search: " + query);
            }
            expect(query, true);
        }
        expect("玩家", true);
        expect("EXAMPLE:meter/HEALTH", true);
        expect("tools", true);
        expect("@ExAmPle", true);
        expect("@\"Status Tools\"", true);
        expect("@health", false);
        expect("@玩家", false);
        expect("@example　玩家\ttools -armor", true);
        expect("@example armor | food 玩家", false);
        expect("armor #locked|@example 玩家", true);
        expect("||armor | |", false);
        expect("-armor -@minecraft", true);
        expect("-@example", false);
        expect("-玩家", false);
        expect("\"Health Bar | [HP]\"", true);
        expect("-\"health bar\"", false);
        expect("\"bar health\"", false);
        expect("\"health bar", true);
        expect("\"health bar | armor", false);
        expect("\"@example\"", false);
        expect(".*", false);
        expect("[", true);
        expect("#unknown", false);
        expect("-#unknown", false);
        expect("#unknown | 玩家", false);
        expect("name:玩家", true);
        expect("name:meter", false);
        expect("id:meter", true);
        expect("id:玩家", false);
        expect("name:\"Health Bar\" -id:armor", true);
        expect("-name:玩家", false);
        expect("id:missing | @example #hi", true);
        expect("id:missing #hi", false);
        for (String query : List.of("@", "#", "-", "-#hi", "name:", "id:", "#unknown", "-#unknown", "@example |", "| a", "\"health bar")) {
            if (HudSearch.parse(query).complete()) {
                throw new AssertionError("Expected a partial or invalid search: " + query);
            }
        }
        for (String query : List.of("", "  ", "@example #locked", "-id:food | name:\"Health Bar\"", "#selected ")) {
            if (!HudSearch.parse(query).complete()) {
                throw new AssertionError("Complete condition: " + query);
            }
        }
        String middle = "name:\"my | bar\" -#hi | id:abc";
        var term = HudSearch.termAt(middle, middle.indexOf("hi") + 1);
        if (!term.prefix().equals("#h") || !term.replace(middle, "#hidden").equals("name:\"my | bar\" -#hidden | id:abc")) {
            throw new AssertionError("Completion lost the exclusion or adjacent conditions");
        }
        if (!HudSearch.termAt("@example ", 9).prefix().isEmpty() || !HudSearch.termAt("a|-@mi", 6).prefix().equals("@mi")) {
            throw new AssertionError("Completion boundaries");
        }
        editing();
        states();
        System.out.println("ShardUI: HUD search terms, alternatives, phrases, exclusions and status filters passed");
    }

    private static void editing() {
        for (String query : List.of("#", "-#lo", "@", "-@", "-#", "name:", "id:", "-", "\"", "food |  ", "\"food", "name:\"food")) {
            expectFilter(query, HudSearch.Status.INCOMPLETE, false);
        }
        for (String query : List.of("health name:", "health #lo", "health |", "id:health -@", "name:\"heal")) {
            expectFilter(query, HudSearch.Status.INCOMPLETE, true);
        }
        for (String query : List.of("#oops", "-#未知", "| health", "health||food", "food | | health", "name:\"\"", "#oops | @", "health | #oops", "health \"\"")) {
            expectFilter(query, HudSearch.Status.INVALID, false);
        }
        expectFilter("name:\"food | water\"", HudSearch.Status.COMPLETE, false);
    }

    private static void expectFilter(String query, HudSearch.Status status, boolean expected) {
        HudSearch search = HudSearch.parse(query);
        if (search.status() != status || search.empty()) {
            throw new AssertionError("Unexpected filter state for " + query);
        }
        expect(query, expected);
    }

    private static void states() {
        List<List<String>> states = List.of(List.of("#LOCKED", "#locked"), List.of("#hidden"),
                List.of("#group"), List.of("#modified"), List.of("#selected"));
        for (int index = 0; index < states.size(); index++) {
            for (String query : states.get(index)) {
                for (int active = 0; active < states.size(); active++) {
                    expect(query, active, active == index);
                    expect("-" + query, active, active != index);
                }
            }
        }
        expect("-#locked -#hidden", true);
        expect("-#locked -#hidden", 0, false);
        expect("-#locked -#hidden", 1, false);
        expect("#modified -#locked @example", 3, true);
        expect("#隐藏", 1, false);
        expect("#锁定", 0, false);
        expect("-#已修改", 0, false);
    }

    private static void expect(String query, boolean expected) {
        expect(query, -1, expected);
    }

    private static void expect(String query, int active, boolean expected) {
        boolean actual = HudSearch.parse(query).matches("example:meter/health", "玩家 Health Bar | [HP]", "Status Tools",
                active == 0, active == 1, active == 2, active == 3, active == 4);
        if (actual != expected) {
            throw new AssertionError("Expected " + expected + " for query " + query + " with active status " + active);
        }
    }
}
