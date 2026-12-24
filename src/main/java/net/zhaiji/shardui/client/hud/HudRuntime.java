package net.zhaiji.shardui.client.hud;

import net.minecraft.client.Minecraft;
import net.zhaiji.shardui.client.screen.ScaleAdjustmentScreen;

public final class HudRuntime {
    private HudRuntime() {}

    public static void bindingsChanged() {
        HudProfiles.initialize();
    }

    public static HudLayout current() {
        if (Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen editor) {
            HudLayout draft = editor.hudLayout();
            if (draft != null) {
                return draft;
            }
        }
        return HudProfiles.current().layout();
    }

    public static boolean editing() {
        return Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen editor && editor.editingLayout();
    }
}
