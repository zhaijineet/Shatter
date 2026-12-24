package net.zhaiji.shardui.client.scale;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import org.jetbrains.annotations.Nullable;

/**
 * 一次布局与绘制共用已应用的草稿快照，不从正在拖动的滑块读取尺寸。
 */
public record ScalePreview(@Nullable Screen parent, int guiSize, int hudSize, double screenMultiplier, double hudMultiplier,
                           boolean followsHud) {
    public static ScalePreview of(@Nullable Screen parent, ScaleDraft draft, String screenTarget) {
        String source = draft.explicit(screenTarget) ? screenTarget : draft.fallback(screenTarget);
        int guiSize = draft.guiSizeChanged() ? draft.size(false) : -1;
        return new ScalePreview(parent, guiSize, draft.size(true), draft.value(screenTarget), draft.value("hud"),
                source.equals("hud"));
    }

    public GuiMetrics metrics(Minecraft minecraft, boolean hud) {
        Window window = minecraft.getWindow();
        int size = hud ? hudSize : guiSize;
        double base = size < 0 ? ScaleRuntime.nativeScale(window) : window.calculateScale(size, minecraft.isEnforceUnicode());
        return new GuiMetrics(window.getWidth(), window.getHeight(), base * (hud ? hudMultiplier : screenMultiplier));
    }
}
