package net.zhaiji.shardui.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.zhaiji.shardui.client.scale.GuiMetrics;
import net.zhaiji.shardui.client.scale.ScaleRuntime;

import javax.annotation.Nullable;

public record HudChat(@Nullable GuiMetrics hud, HudTransform transform, double opacity, double mouseX, double mouseY) {
    private static final String CHAT = "minecraft:chat";
    private static double nativeHorizontal;
    private static double nativeVertical;

    public static void position(double horizontal, double vertical) {
        nativeHorizontal = horizontal;
        nativeVertical = vertical;
    }

    @Nullable
    public static HudChat at(double mouseX, double mouseY) {
        HudLayout layout = HudRuntime.current();
        if (!layout.active() || !HudLayers.editable(CHAT)) {
            return new HudChat(null, HudTransform.IDENTITY, 1, mouseX, mouseY);
        }
        if (layout.hidden(CHAT)) {
            return null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        GuiMetrics hud = ScaleRuntime.hud(minecraft);
        HudTransform transform = layout.transform(CHAT, HudLayers.bounds(), hud.width(), hud.height());
        double opacity = layout.opacity(CHAT);
        if (transform.identity()) {
            return new HudChat(null, transform, opacity, mouseX, mouseY);
        }
        transform = new HudTransform(transform.scale(), transform.horizontal(nativeHorizontal), transform.vertical(nativeVertical));
        double ratio = minecraft.getWindow().getGuiScale() / hud.scale();
        return new HudChat(hud, transform, opacity, (mouseX * ratio - transform.offsetX()) / transform.scale(),
                (mouseY * ratio - transform.offsetY()) / transform.scale());
    }

    public void draw(GuiGraphics graphics, Runnable render) {
        if (hud == null) {
            HudMeasurement.opacity(graphics, opacity, render);
            return;
        }
        ScaleRuntime.draw(graphics, hud, ScaleRuntime.isBackgroundLayer(), () ->
                HudMeasurement.opacity(graphics, opacity, () -> HudMeasurement.transform(graphics, transform, render)));
    }

    public double inputY() {
        // 命中检测在聊天界面投影中执行，原版从窗口底边反算消息和队列的纵坐标。
        return hud == null ? mouseY : mouseY + Minecraft.getInstance().getWindow().getGuiScaledHeight() - hud.height();
    }
}
