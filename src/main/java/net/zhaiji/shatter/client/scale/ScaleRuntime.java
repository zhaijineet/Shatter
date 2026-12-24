package net.zhaiji.shatter.client.scale;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.zhaiji.shatter.client.screen.HudProfilesScreen;
import net.zhaiji.shatter.client.screen.ScaleAdjustmentScreen;
import net.zhaiji.shatter.config.ShatterClientConfig;
import net.zhaiji.shatter.mixin.ClientHooksAccessor;
import net.zhaiji.shatter.mixin.WindowAccessor;

import org.jetbrains.annotations.Nullable;
import java.util.List;

public final class ScaleRuntime {
    private record View(Window window, GuiMetrics metrics, @Nullable GuiGraphicsExtractor graphics, float projectionScale, boolean backgroundLayer) {}

    private static final CallScope<View> ACTIVE = new CallScope<>();
    private static boolean refreshing;

    private ScaleRuntime() {}

    public static double nativeScale(Window window) {
        double scale = ((WindowAccessor) (Object) window).shatter$getNativeScale();
        return scale > 0 && Double.isFinite(scale) ? scale : 1.0;
    }

    private static GuiMetrics metrics(Window window, double scale) {
        return new GuiMetrics(window.getWidth(), window.getHeight(), scale);
    }

    public static boolean editing(Minecraft minecraft) {
        if (minecraft.screen == null) {
            return false;
        }
        if (minecraft.screen instanceof ScaleAdjustmentScreen || minecraft.screen instanceof HudProfilesScreen) {
            return true;
        }
        var layers = ClientHooksAccessor.shatter$getGuiLayers();
        for (int index = layers.size() - 1; index >= 0; index--) {
            Screen layer = layers.get(index);
            if (layer instanceof ScaleAdjustmentScreen || layer instanceof HudProfilesScreen) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static ScalePreview preview(Minecraft minecraft) {
        if (minecraft.screen instanceof ScaleAdjustmentScreen editor) {
            return editor.preview();
        }
        if (minecraft.screen != null) {
            var layers = ClientHooksAccessor.shatter$getGuiLayers();
            for (int index = layers.size() - 1; index >= 0; index--) {
                if (layers.get(index) instanceof ScaleAdjustmentScreen editor) {
                    return editor.preview();
                }
            }
        }
        return null;
    }

    // NeoForge先移除编辑层再切换界面，只有原界面确实保留时才同步还原它。
    public static void restoreParent(Minecraft minecraft, @Nullable Screen previous) {
        if (previous instanceof ScaleAdjustmentScreen editor && minecraft.screen != null && minecraft.screen == editor.preview().parent()) {
            ScreenInput.preserve(minecraft.screen, () -> refresh(minecraft));
        } else if (minecraft.screen instanceof ScaleAdjustmentScreen editor && previous != editor) {
            // 上层界面可能已经接收了松键事件。
            editor.cancelInteraction();
        }
    }

    public static GuiMetrics hud(Minecraft minecraft) {
        Window window = minecraft.getWindow();
        if (!ShatterClientConfig.SPEC.isLoaded()) {
            return metrics(window, nativeScale(window));
        }
        ScalePreview preview = preview(minecraft);
        if (preview != null && preview.parent() == null) {
            return preview.metrics(minecraft, true);
        }
        int size = ScaleRules.hudSize();
        double base = size < 0 ? nativeScale(window) : window.calculateScale(size, minecraft.isEnforceUnicode());
        return metrics(window, base * ScaleRules.hudMultiplier());
    }

    public static GuiMetrics screen(Minecraft minecraft, @Nullable Screen screen) {
        Window window = minecraft.getWindow();
        double base = nativeScale(window);
        if (screen instanceof ScaleAdjustmentScreen || screen instanceof HudProfilesScreen) {
            return metrics(window, Math.min(base, window.calculateScale(0, false)));
        }
        if (screen == null || !ShatterClientConfig.SPEC.isLoaded()) {
            return metrics(window, base);
        }
        ScalePreview preview = preview(minecraft);
        if (preview != null && preview.parent() == screen) {
            return preview.followsHud() ? hud(minecraft) : preview.metrics(minecraft, false);
        }
        if (screen instanceof ChatScreen && !ScaleRules.hasRule(screen)) {
            return hud(minecraft);
        }
        return metrics(window, base * ScaleRules.screenMultiplier(screen));
    }

    @Nullable
    public static GuiMetrics current(Window window) {
        View view = ACTIVE.current();
        return view != null && view.window() == window ? view.metrics() : null;
    }

    public static double inputSize(double original, boolean horizontal) {
        Window window = Minecraft.getInstance().getWindow();
        GuiMetrics metrics = current(window);
        if (metrics == null || metrics.scale() == nativeScale(window)) {
            return original;
        }
        return horizontal ? metrics.projectionWidth() : metrics.projectionHeight();
    }

    public static double scale(Window window) {
        GuiMetrics metrics = current(window);
        return metrics == null ? nativeScale(window) : metrics.scale();
    }

    public static float projectionScale() {
        View view = ACTIVE.current();
        return view == null ? 1.0F : view.projectionScale();
    }

    public static void layout(Minecraft minecraft, GuiMetrics metrics, Runnable action) {
        View previous = ACTIVE.current();
        if (previous != null && previous.window() == minecraft.getWindow() && previous.metrics().equals(metrics)) {
            action.run();
            return;
        }
        ACTIVE.run(new View(minecraft.getWindow(), metrics, previous == null ? null : previous.graphics(),
                projectionScale(), previous != null && previous.backgroundLayer()), action);
    }

    public static void input(Minecraft minecraft, Runnable action) {
        if (minecraft.screen == null || minecraft.getOverlay() != null) {
            action.run();
            return;
        }
        layout(minecraft, screen(minecraft, minecraft.screen), action);
    }

    public static void frame(Runnable action) {
        View previous = ACTIVE.current();
        if (previous == null) {
            action.run();
        } else {
            ACTIVE.run(null, action);
        }
    }

    public static boolean isBackgroundLayer() {
        View view = ACTIVE.current();
        return view != null && view.backgroundLayer();
    }

    public static void draw(GuiGraphicsExtractor graphics, GuiMetrics metrics, Runnable action) {
        draw(graphics, metrics, false, action);
    }

    public static void draw(GuiGraphicsExtractor graphics, GuiMetrics metrics, boolean backgroundLayer, Runnable action) {
        Window window = Minecraft.getInstance().getWindow();
        View previous = ACTIVE.current();
        float previousScale = previous != null && previous.graphics() == graphics ? previous.projectionScale() : 1.0F;
        float projectionScale = (float) (metrics.scale() / nativeScale(window));
        View view = new View(window, metrics, graphics, projectionScale, backgroundLayer);
        ACTIVE.run(view, () -> GuiProjection.draw(graphics, previousScale, projectionScale, action));
    }

    public static void drawHud(GuiGraphicsExtractor graphics, Runnable action) {
        draw(graphics, hud(Minecraft.getInstance()), action);
    }

    public static void refresh(Minecraft minecraft) {
        if (refreshing || minecraft.screen == null || !minecraft.isSameThread()) {
            return;
        }
        refreshing = true;
        try {
            Screen top = minecraft.screen;
            for (Screen layer : List.copyOf(ClientHooksAccessor.shatter$getGuiLayers())) {
                if (minecraft.screen != top) {
                    return;
                }
                resizeIfChanged(minecraft, layer);
            }
            if (minecraft.screen == top) {
                resizeIfChanged(minecraft, top);
            }
        } finally {
            refreshing = false;
        }
    }

    private static void resizeIfChanged(Minecraft minecraft, Screen screen) {
        GuiMetrics metrics = screen(minecraft, screen);
        if (screen.width != metrics.width() || screen.height != metrics.height()) {
            resizeLayer(minecraft, screen, metrics, () -> screen.resize(metrics.width(), metrics.height()));
        }
    }

    public static void resizeLayer(Minecraft minecraft, Screen screen, GuiMetrics metrics, Runnable resize) {
        ScalePreview preview = preview(minecraft);
        if (preview != null && preview.parent() == screen) {
            layout(minecraft, metrics, () -> ScreenInput.preserve(screen, resize));
        } else {
            layout(minecraft, metrics, resize);
        }
    }
}
