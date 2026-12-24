package net.zhaiji.shatter.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;

public record HudChat(@Nullable GuiMetrics hud, HudTransform transform) {
    private static final String CHAT = "minecraft:chat";
    private static final HudChat UNCHANGED = new HudChat(null, HudTransform.IDENTITY);
    private static double nativeHorizontal;
    private static double nativeVertical;

    public static void position(double horizontal, double vertical) {
        nativeHorizontal = horizontal;
        nativeVertical = vertical;
    }

    @Nullable
    public static HudChat current() {
        HudLayout layout = HudRuntime.current();
        if (!layout.active() || !HudLayers.editable(CHAT)) {
            return UNCHANGED;
        }
        if (layout.hidden(CHAT)) {
            return null;
        }
        GuiMetrics hud = ScaleRuntime.hud(Minecraft.getInstance());
        HudTransform transform = layout.transform(CHAT, HudLayers.bounds(), hud.width(), hud.height());
        if (transform.identity()) {
            return UNCHANGED;
        }
        return new HudChat(hud, new HudTransform(transform.scale(), transform.horizontal(nativeHorizontal), transform.vertical(nativeVertical)));
    }

    public void draw(GuiGraphicsExtractor graphics, Runnable render) {
        if (hud == null) {
            render.run();
            return;
        }
        ScaleRuntime.draw(graphics, hud, ScaleRuntime.isBackgroundLayer(), () -> HudMeasurement.transform(graphics, transform, render));
    }

    public int prepareClick(ActiveTextCollector collector, int screenHeight) {
        if (hud == null) {
            return screenHeight;
        }
        // 点击收集器在聊天界面坐标中检测，原版随后还会叠加自己的文本缩放和边距。
        float ratio = (float) (hud.scale() / ScaleRuntime.scale(Minecraft.getInstance().getWindow()));
        var parameters = collector.defaultParameters();
        Matrix3x2f pose = new Matrix3x2f(parameters.pose()).scale(ratio, ratio)
                .translate((float) transform.offsetX(), (float) transform.offsetY())
                .scale((float) transform.scale(), (float) transform.scale());
        collector.defaultParameters(parameters.withPose(pose));
        return hud.height();
    }
}
