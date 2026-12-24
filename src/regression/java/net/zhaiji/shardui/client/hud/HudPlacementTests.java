package net.zhaiji.shardui.client.hud;

import net.zhaiji.shardui.client.hud.HudPlacement.Position;

import java.util.List;

public final class HudPlacementTests {
    private HudPlacementTests() {}

    public static void run() {
        topAndBottom();
        positionPage();
        selectionAndHandles();
        crowded();
        stability();
        System.out.println("ShardUI: HUD toolbar placement, clearance, crowded screens and stability passed");
    }

    private static void topAndBottom() {
        HudPlacement placement = new HudPlacement();
        HudBox health = new HudBox(119.5, 2, 200.5, 11.25);
        HudBox armor = new HudBox(69, 191, 150, 200);
        HudBox food = new HudBox(170, 201, 251, 210);
        HudBox experience = new HudBox(69, 211, 251, 216);
        HudBox hotbar = new HudBox(69, 218, 251, 240);
        List<HudBox> visible = List.of(health, armor, food, experience, hotbar);
        Position initial = placement.place(320, 240, 268, 24, List.of(), List.of(hotbar));
        check(initial.equals(new Position(26, 6)));
        Position basic = placement.place(320, 240, 268, 72, List.of(health), visible);
        check(basic.left() == 26 && basic.top() >= health.bottom() + 6 && basic.top() + 72 <= armor.top());
        Position compact = placement.place(320, 240, 308, 84, List.of(health), visible);
        check(compact.left() >= 0 && compact.left() + 308 <= 320);
        check(compact.top() >= health.bottom() + 6 && compact.top() + 84 <= armor.top());
    }

    private static void positionPage() {
        HudBox health = new HudBox(234, 0, 342, 12);
        HudBox locked = new HudBox(150, 18, 426, 55);
        HudBox hotbar = new HudBox(166, 290, 410, 324);
        Position position = new HudPlacement().place(576, 324, 268, 132, List.of(health), List.of(health, locked, hotbar));
        check(position.top() >= locked.bottom() && position.top() + 132 <= hotbar.top());
        HudBox middle = new HudBox(240, 0, 340, 360);
        Position side = new HudPlacement().place(640, 360, 268, 132, List.of(middle), List.of(middle));
        check(side.left() >= middle.right() + 6 && side.left() + 268 <= 640 && side.top() == 6);
    }

    private static void selectionAndHandles() {
        HudBox first = new HudBox(0, 0, 80, 20);
        HudBox second = new HudBox(240, 220, 320, 240);
        Position middle = new HudPlacement().place(320, 240, 268, 96, List.of(first, second), List.of(first, second));
        check(middle.top() >= first.bottom() + 6 && middle.top() + 96 <= second.top() - 6);
        HudBox handle = new HudBox(24, 32, 24, 32);
        Position beside = new HudPlacement().place(320, 240, 268, 72, List.of(handle), List.of());
        check(beside.left() >= handle.right() + 6 && beside.left() + 268 <= 320);
    }

    private static void crowded() {
        HudBox upper = new HudBox(0, 0, 268, 46);
        HudBox lower = new HudBox(0, 124, 268, 184);
        Position exact = new HudPlacement().place(268, 184, 268, 72, List.of(upper), List.of(upper, lower));
        check(exact.equals(new Position(0, 52)));
        Position narrow = new HudPlacement().place(200, 120, 268, 132, List.of(), List.of(upper));
        check(narrow.equals(new Position(0, 0)));

        HudBox selected = new HudBox(0, 0, 5, 24);
        HudBox large = new HudBox(0, 50, 100, 100);
        Position priority = new HudPlacement().place(100, 100, 100, 50, List.of(selected), List.of(selected, large));
        check(priority.top() == 30);
        List<HudBox> visible = List.of(new HudBox(0, 0, 20, 50), new HudBox(20, 0, 40, 50), large);
        Position smallerArea = new HudPlacement().place(100, 100, 100, 50, List.of(), visible);
        check(smallerArea.top() == 0);
    }

    private static void stability() {
        HudPlacement placement = new HudPlacement();
        HudBox health = new HudBox(100, 0, 220, 20);
        Position start = placement.place(320, 240, 268, 72, List.of(health), List.of(health));
        for (double offset : new double[]{1, -1, 2.5, -2.5}) {
            HudBox moved = health.move(0, offset);
            check(placement.place(320, 240, 268, 72, List.of(moved), List.of(moved)).equals(start));
        }
        check(placement.place(320, 240, 268, 72, List.of(), List.of()).equals(start));
        placement.clear();
        check(placement.place(320, 240, 268, 72, List.of(), List.of()).top() == 6);

        HudPlacement crowded = new HudPlacement();
        HudBox bar = new HudBox(20, 0, 81, 50);
        check(crowded.place(100, 50, 50, 50, List.of(), List.of(bar)).left() == 0);
        check(crowded.place(100, 50, 50, 50, List.of(), List.of(bar.move(-1, 0))).left() == 0);
        check(crowded.place(100, 50, 50, 50, List.of(), List.of(bar.move(-5, 0))).left() == 50);
    }

    private static void check(boolean result) {
        if (!result) {
            throw new AssertionError();
        }
    }
}
