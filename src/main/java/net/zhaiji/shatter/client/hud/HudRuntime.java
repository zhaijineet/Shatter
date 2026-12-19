package net.zhaiji.shatter.client.hud;

import net.minecraft.client.Minecraft;
import net.zhaiji.shatter.client.screen.ScaleAdjustmentScreen;
import net.zhaiji.shatter.config.ShatterClientConfig;

public final class HudRuntime {
    private static volatile HudLayout saved = HudLayout.DEFAULT;

    private HudRuntime() {}

    public static void reload() {
        saved = ShatterClientConfig.SPEC.isLoaded()
                ? HudLayout.read(ShatterClientConfig.HUD_LAYOUT.get(), ShatterClientConfig.HUD_SNAP.get())
                : HudLayout.DEFAULT;
    }

    public static HudLayout current() {
        if (Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen editor) {
            HudLayout draft = editor.hudLayout();
            if (draft != null) {
                return draft;
            }
        }
        return saved;
    }

    public static boolean editing() {
        return Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen editor && editor.editingLayout();
    }
}
