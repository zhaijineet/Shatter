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

import java.util.BitSet;

/**
 * 用同一帧绘制前的背景淡化图层，兼容自行改色、反色和分批提交的绘制。
 */
final class HudOpacity {
    private static int texture;
    private static int width;
    private static int height;
    private static boolean drawing;
    private static boolean used;
    private static final int TILE = 256;
    private static final BitSet TILES = new BitSet();
    private static GuiGraphics sprites;
    private static double scale;

    private HudOpacity() {}

    static void beginFrame() {
        if (!used) {
            release();
        }
        used = false;
    }

    private static void release() {
        if (texture != 0 && !drawing) {
            GlStateManager._deleteTexture(texture);
            texture = 0;
        }
    }

    static void draw(GuiGraphics graphics, double opacity, Runnable render) {
        draw(graphics, opacity, render, false);
    }

    static void draw(GuiGraphics graphics, double opacity, Runnable render, boolean spriteLayer) {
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
            TILES.clear();
            if (spriteLayer) {
                scale = minecraft.getWindow().getGuiScale();
                sprites = graphics;
            } else {
                // 自绘图层可能绕过GuiGraphics，必须在回调前备份整个目标。
                copy(target.viewWidth, target.viewHeight, -1);
            }
            render.run();
            sprites = null;
            if (spriteLayer && TILES.isEmpty()) {
                return;
            }
            flush(graphics);
            if (target.frameBufferId == GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)) {
                blend(shader, (float) opacity);
            }
        } finally {
            sprites = null;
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

    static boolean capturing(GuiGraphics graphics) {
        return sprites == graphics;
    }

    // 即时渲染必须先备份再绘制。重叠的心形和状态图标只在首次触及分块时复制背景。
    static void capture(double left, double top, double right, double bottom) {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        int columns = Math.ceilDiv(target.viewWidth, TILE);
        int first = Math.clamp((long) Math.floor(left * scale) - 2, 0, target.viewWidth);
        int last = Math.clamp((long) Math.ceil(right * scale) + 2, 0, target.viewWidth);
        int low = Math.clamp((long) Math.floor(target.viewHeight - bottom * scale) - 2, 0, target.viewHeight);
        int high = Math.clamp((long) Math.ceil(target.viewHeight - top * scale) + 2, 0, target.viewHeight);
        if (first >= last || low >= high) {
            return;
        }
        for (int row = low / TILE; row <= (high - 1) / TILE; row++) {
            for (int column = first / TILE; column <= (last - 1) / TILE; column++) {
                int index = row * columns + column;
                if (!TILES.get(index)) {
                    copy(target.viewWidth, target.viewHeight, index);
                    TILES.set(index);
                }
            }
        }
    }

    private static void copy(int targetWidth, int targetHeight, int index) {
        used = true;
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
            int columns = Math.ceilDiv(width, TILE);
            int x = index < 0 ? 0 : index % columns * TILE;
            int y = index < 0 ? 0 : index / columns * TILE;
            GlStateManager._glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x, y, x, y,
                    index < 0 ? width : Math.min(TILE, width - x), index < 0 ? height : Math.min(TILE, height - y));
        } finally {
            GlStateManager._bindTexture(binding);
        }
    }

    private static void quad(BufferBuilder buffer, float left, float bottom, float right, float top) {
        buffer.addVertex(left, bottom, 0);
        buffer.addVertex(right, bottom, 0);
        buffer.addVertex(right, top, 0);
        buffer.addVertex(left, top, 0);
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
            if (TILES.isEmpty()) {
                quad(buffer, 0, 0, 1, 1);
            } else {
                int columns = Math.ceilDiv(width, TILE);
                for (int index = TILES.nextSetBit(0); index >= 0; index = TILES.nextSetBit(index + 1)) {
                    int x = index % columns * TILE;
                    int y = index / columns * TILE;
                    quad(buffer, (float) x / width, (float) y / height,
                            (float) Math.min(width, x + TILE) / width, (float) Math.min(height, y + TILE) / height);
                }
            }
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
