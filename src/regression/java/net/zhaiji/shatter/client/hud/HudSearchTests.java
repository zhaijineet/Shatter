package net.zhaiji.shatter.client.hud;

import java.util.List;

public final class HudSearchTests {
    private HudSearchTests() {}

    public static void run() {
        for (String query : List.of("", "  \t　", "||", "-", "@", "#", "-@", "-#", "\"", "\"\"")) {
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
        expect("#unknown | 玩家", true);
        states();
        System.out.println("Shatter: HUD search terms, alternatives, phrases, exclusions and status filters passed");
    }

    private static void states() {
        List<List<String>> states = List.of(List.of("#LOCKED", "#锁定"), List.of("#hidden", "#隐藏"),
                List.of("#group", "#组合"), List.of("#modified", "#已修改"), List.of("#selected", "#已选"));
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
        expect("#已修改 -#锁定 @example", 3, true);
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
