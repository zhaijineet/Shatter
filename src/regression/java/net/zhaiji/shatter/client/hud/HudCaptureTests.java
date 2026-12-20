package net.zhaiji.shatter.client.hud;

import java.util.List;

public final class HudCaptureTests {
    private HudCaptureTests() {}

    public static void run() {
        HudCapture.Session session = new HudCapture.Session();
        HudBox initial = new HudBox(1, 2, 3, 4);
        HudBox moved = initial.move(20, 10);
        session.record("sample:mana", initial, 0);
        check(!session.active && session.records.isEmpty());
        session.start(15, 1000);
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
        session.start(0, 17000);
        session.tick(200000);
        check(session.active && session.records.isEmpty() && session.remainingSeconds(200000) == 0);
        System.out.println("Shatter: HUD capture duration, deduplication and latest bounds passed");
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
