package net.zhaiji.shatter.client.scale;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Matrix4f;

public final class GuiProjection {
    private GuiProjection() {}

    static void nestedFrame(GuiGraphics graphics, Runnable action) {
        graphics.flush();
        Matrix4f previous = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        try {
            action.run();
        } finally {
            RenderSystem.setProjectionMatrix(previous, sorting);
        }
    }

    static void draw(GuiGraphics graphics, GuiMetrics metrics, Runnable action) {
        Matrix4f projection = new Matrix4f().setOrtho(0, (float) metrics.projectionWidth(), (float) metrics.projectionHeight(), 0,
                1000, ClientHooks.getGuiFarPlane());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        if (sorting == VertexSorting.ORTHOGRAPHIC_Z && projection.equals(RenderSystem.getProjectionMatrix())) {
            action.run();
            return;
        }
        Matrix4f previous = new Matrix4f(RenderSystem.getProjectionMatrix());
        graphics.flush();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.ORTHOGRAPHIC_Z);
        try {
            action.run();
            graphics.flush();
        } finally {
            RenderSystem.setProjectionMatrix(previous, sorting);
        }
    }

    public static void entity(GuiGraphics graphics, Runnable action) {
        var window = Minecraft.getInstance().getWindow();
        GuiMetrics metrics = ScaleRuntime.current(window);
        if (metrics == null || metrics.scale() == ScaleRuntime.nativeScale(window)) {
            action.run();
            return;
        }
        draw(graphics, metrics, action);
    }

    public static void directEntity(GuiGraphics graphics, MultiBufferSource buffers, Runnable action) {
        var window = Minecraft.getInstance().getWindow();
        GuiMetrics metrics = ScaleRuntime.current(window);
        if (metrics == null || metrics.scale() == ScaleRuntime.nativeScale(window)) {
            action.run();
            return;
        }
        if (buffers == graphics.bufferSource() || !(buffers instanceof MultiBufferSource.BufferSource separate)) {
            draw(graphics, metrics, action);
            return;
        }
        // 独立批次不受GuiGraphics.flush影响，必须在它自己的投影下提交。
        separate.endBatch();
        draw(graphics, metrics, () -> {
            action.run();
            separate.endBatch();
        });
    }
}
