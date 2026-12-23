package net.zhaiji.shatter.client.hud;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.GlStateBackup;
import org.lwjgl.opengl.ARBImaging;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * 用同一帧绘制前的背景淡化图层，兼容自行改色、反色和分批提交的绘制。
 */
final class HudOpacity {
    private static int texture;
    private static int width;
    private static int height;
    private static boolean drawing;

    private HudOpacity() {}

    static void release() {
        if (texture != 0 && !drawing) {
            GlStateManager._deleteTexture(texture);
            texture = 0;
        }
    }

    static void draw(GuiGraphics graphics, double opacity, Runnable render) {
        Minecraft minecraft = Minecraft.getInstance();
        ShaderInstance shader = minecraft.gameRenderer.blitShader;
        RenderTarget target = minecraft.getMainRenderTarget();
        // 不切换第三方帧缓冲，也不尝试从未知尺寸或多采样的目标复制像素。
        if (drawing || shader == null || target.frameBufferId != GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
                || target.frameBufferId != GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)
                || GL11.glGetInteger(GL13.GL_SAMPLES) > 0 || GlStateManager.Viewport.x() != 0 || GlStateManager.Viewport.y() != 0
                || GlStateManager.Viewport.width() != target.viewWidth || GlStateManager.Viewport.height() != target.viewHeight) {
            render.run();
            return;
        }
        drawing = true;
        try {
            flush(graphics);
            copy(target.viewWidth, target.viewHeight);
            render.run();
            flush(graphics);
            if (target.frameBufferId == GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)) {
                blend(shader, (float) opacity);
            }
        } finally {
            drawing = false;
        }
    }

    static GlStateBackup backup() {
        GlStateBackup state = new GlStateBackup();
        RenderSystem.backupGlState(state);
        return state;
    }

    private static void flush(GuiGraphics graphics) {
        GlStateBackup state = backup();
        try {
            graphics.flush();
        } finally {
            RenderSystem.restoreGlState(state);
        }
    }

    private static void copy(int targetWidth, int targetHeight) {
        int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (texture == 0 || width != targetWidth || height != targetHeight) {
                if (texture == 0) {
                    texture = GlStateManager._genTexture();
                }
                width = targetWidth;
                height = targetHeight;
                GlStateManager._bindTexture(texture);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, null);
            }
            GlStateManager._bindTexture(texture);
            GlStateManager._glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
        } finally {
            GlStateManager._bindTexture(binding);
        }
    }

    private static void blend(ShaderInstance shader, float opacity) {
        GlStateBackup state = backup();
        float[] color = new float[4];
        GL11.glGetFloatv(ARBImaging.GL_BLEND_COLOR, color);
        int colorEquation = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
        int alphaEquation = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.disableScissor();
            RenderSystem.disableColorLogicOp();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.enableBlend();
            RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
            GL14.glBlendColor(0, 0, 0, opacity);
            RenderSystem.blendFuncSeparate(GL14.GL_ONE_MINUS_CONSTANT_ALPHA, GL14.GL_CONSTANT_ALPHA,
                    GL14.GL_ONE_MINUS_CONSTANT_ALPHA, GL14.GL_CONSTANT_ALPHA);
            shader.setSampler("DiffuseSampler", texture);
            shader.apply();
            BufferBuilder buffer = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLIT_SCREEN);
            buffer.addVertex(0, 0, 0);
            buffer.addVertex(1, 0, 0);
            buffer.addVertex(1, 1, 0);
            buffer.addVertex(0, 1, 0);
            BufferUploader.draw(buffer.buildOrThrow());
        } finally {
            shader.clear();
            GlStateManager._glUseProgram(program);
            GlStateManager._bindTexture(binding);
            GlStateManager._activeTexture(unit);
            GL14.glBlendColor(color[0], color[1], color[2], color[3]);
            GL20.glBlendEquationSeparate(colorEquation, alphaEquation);
            RenderSystem.restoreGlState(state);
        }
    }
}
