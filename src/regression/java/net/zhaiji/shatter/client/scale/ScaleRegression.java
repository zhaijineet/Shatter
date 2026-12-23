package net.zhaiji.shatter.client.scale;

import net.zhaiji.shatter.client.hud.HudAlignmentTests;
import net.zhaiji.shatter.client.hud.HudCaptureTests;
import net.zhaiji.shatter.client.hud.HudLayerBoundsTests;
import net.zhaiji.shatter.client.hud.HudLayoutTests;
import net.zhaiji.shatter.client.hud.HudProfileTests;
import net.zhaiji.shatter.client.hud.HudSearchTests;
import net.zhaiji.shatter.client.hud.HudTransitionTests;
import net.zhaiji.shatter.client.hud.HudTreeTests;
import net.zhaiji.shatter.client.screen.HudCanvasTests;
import net.zhaiji.shatter.client.screen.RuleNameTests;

public final class ScaleRegression {
    public static void main(String[] arguments) {
        RuleTests.run();
        RuleNameTests.run();
        HudLayoutTests.run();
        HudLayerBoundsTests.run();
        HudSearchTests.run();
        HudAlignmentTests.run();
        HudCaptureTests.run();
        HudCanvasTests.run();
        HudTreeTests.run();
        HudProfileTests.run();
        HudTransitionTests.run();
        dimensionsAndPointer();
        writeBack();
        reentrantCalls();
        System.out.println("Shatter: rule, label, coordinate, write-back and nested scope checks passed");
    }

    private static void dimensionsAndPointer() {
        for (double multiplier : new double[]{0.25, 0.75, 0.85, 0.9, 1.0, 1.5, 4.0}) {
            for (int size = 1; size <= 6; size++) {
                GuiMetrics metrics = new GuiMetrics(2561, 1441, size * multiplier);
                check(metrics.width() == Math.ceil(2561 / (size * multiplier)));
                check(metrics.height() == Math.ceil(1441 / (size * multiplier)));
                check(Math.abs(metrics.projectionWidth() * metrics.scale() - 2561) < 0.001);
                check(Math.abs(metrics.projectionHeight() * metrics.scale() - 1441) < 0.001);
                check(GuiMetrics.cursor(0, 640, metrics.projectionWidth(), 1280) == (int) (1280.5 / metrics.scale()));
                check(GuiMetrics.cursor(0, 719.99, metrics.projectionHeight(), 720) == (int) (719.99 * 1441 / 720 / metrics.scale()));
                check(GuiMetrics.cursor(Integer.MAX_VALUE, 21, metrics.projectionWidth(), 1280) == Integer.MAX_VALUE);
            }
        }
        GuiMetrics title = new GuiMetrics(1920, 1080, 3 * 1.2);
        check(title.width() == 534 && title.height() == 300);
        for (int size = 1; size <= 9; size++) {
            for (int percent = 25; percent <= 400; percent++) {
                GuiMetrics metrics = new GuiMetrics(3840, 2160, size * (percent / 100.0));
                check(metrics.width() == Math.ceilDiv(3840 * 100, size * percent));
                check(metrics.height() == Math.ceilDiv(2160 * 100, size * percent));
            }
        }
        check(new GuiMetrics(1080, 1920, 3 * 1.2).width() == 300);
        check(new GuiMetrics(1080, 1920, 3.6 - 1.0E-10).width() == 301);
        check(GuiMetrics.cursor(0, 1320, title.projectionWidth(), 1920) == 366);
        check(GuiMetrics.cursor(0, 1322, title.projectionWidth(), 1920) == 367);
        check(GuiMetrics.cursor(0, 660, title.projectionWidth(), 960) == 366);
        check(GuiMetrics.cursor(38, 5, 640, 0) == 38);
        check(new GuiMetrics(0, 0, 1.5).width() == 1);
        check(GuiMetrics.cursor(0, -0.5, 650, 1300) == -1);
    }

    private static void writeBack() {
        check(GuiMetrics.externalScale(3.6, 3.6, 4.0) == 4.0);
        check(GuiMetrics.externalScale(2.75, 3.6, 4.0) == 2.75);
        check(GuiMetrics.externalScale(2.0, 2.0, 4.0) == 2.0);
    }

    private static void reentrantCalls() {
        CallScope<GuiMetrics> scope = new CallScope<>();
        GuiMetrics input = new GuiMetrics(1920, 1080, 2.55);
        GuiMetrics editor = new GuiMetrics(1920, 1080, 3);
        GuiMetrics hud = new GuiMetrics(1920, 1080, 1.5);
        IllegalStateException failure = new IllegalStateException("expected");
        scope.run(input, () -> {
            scope.run(editor, () -> {
                check(scope.current() == editor);
                try {
                    scope.run(null, () -> {
                        check(scope.current() == null);
                        scope.run(hud, () -> {
                            check(scope.current() == hud);
                            throw failure;
                        });
                    });
                    throw new AssertionError("Swallowed failure");
                } catch (IllegalStateException actual) {
                    check(actual == failure);
                }
                check(scope.current() == editor);
            });
            check(scope.current() == input);
            check(java.util.concurrent.CompletableFuture.supplyAsync(scope::current).join() == null);
        });
        check(scope.current() == null);
    }

    private static void check(boolean passed) {
        if (!passed) {
            throw new AssertionError();
        }
    }
}
