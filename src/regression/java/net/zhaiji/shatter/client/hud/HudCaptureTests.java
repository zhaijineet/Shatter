package net.zhaiji.shatter.client.hud;

import net.minecraft.client.gui.navigation.ScreenRectangle;

import java.util.List;
import java.util.Map;

public final class HudCaptureTests {
    private HudCaptureTests() {}

    public static void run() {
        HudCapture.Session session = new HudCapture.Session();
        HudBox initial = new HudBox(1, 2, 3, 4);
        HudBox moved = initial.move(20, 10);
        session.record("sample:mana", initial, 0);
        check(!session.active && session.records.isEmpty());
        session.start(15, 1000, "", null);
        check(!session.targets("sample:mana") && !session.targets(""));
        check(session.remainingSeconds(1000) == 15 && session.remainingSeconds(1001) == 15);
        session.record("sample:mana", initial, 1100);
        session.record("sample:skill", initial, 1200);
        session.record("sample:mana", moved, 1300);
        check(List.copyOf(session.records.keySet()).equals(List.of("sample:mana", "sample:skill")));
        HudCapture.Entry mana = session.records.get("sample:mana");
        check(mana.bounds == moved && mana.lastSeen == 1300);
        session.tick(15999);
        check(session.active && session.remainingSeconds(15999) == 1);
        session.tick(16000);
        session.record("sample:mana", initial, 16001);
        check(!session.active && session.remainingSeconds(16000) == 0 && mana.bounds == moved);
        HudCapture.ProfileReturn destination = new HudCapture.ProfileReturn("second", -1, Map.of());
        session.start(0, 17000, "sample:mana", destination);
        session.tick(200000);
        check(session.active && session.records.isEmpty() && session.remainingSeconds(200000) == 0);
        check(session.targets("sample:mana") && !session.targets("sample:skill") && session.takeTarget("second").isEmpty());
        session.record("sample:mana", moved, 200001);
        check(session.takeTarget("first").isEmpty() && session.takeTarget("second").equals("sample:mana"));
        check(session.takeTarget("second").isEmpty() && session.targets("sample:mana"));
        session.leaveLevel(true);
        check(!session.active && session.records.isEmpty() && !session.targets("sample:mana"));
        check(session.destination == destination && session.pending());
        session.leaveLevel(false);
        check(session.destination == null && !session.pending());
        session.start(15, 0, "sample:mana", destination);
        session.tick(15000);
        check(!session.targets("sample:mana"));
        session.leaveLevel(true);
        check(session.takeTarget("second").isEmpty() && session.destination == destination);
        session.leaveLevel(false);
        check(!session.pending());
        captureScissors();
        System.out.println("Shatter: HUD capture duration, latest bounds, return drafts and hidden target clipping passed");
    }

    private static void captureScissors() {
        ScreenRectangle container = new ScreenRectangle(5, 5, 20, 20);
        ScreenRectangle element = new ScreenRectangle(10, 0, 20, 30);
        ScreenRectangle overlap = new ScreenRectangle(10, 5, 15, 20);
        HudMeasurement.CaptureScissors nested = new HudMeasurement.CaptureScissors(container);
        check(nested.push(element).equals(overlap));
        check(nested.push(new ScreenRectangle(30, 30, 1, 1)).equals(ScreenRectangle.empty()));
        check(nested.pop().equals(overlap) && nested.pop().equals(container));
        HudMeasurement.CaptureScissors layer = new HudMeasurement.CaptureScissors(null);
        check(layer.push(element).equals(element) && layer.pop() == null);
        check(layer.push(ScreenRectangle.empty()).equals(ScreenRectangle.empty()));
        check(layer.push(element).equals(ScreenRectangle.empty()));
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
