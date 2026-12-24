package net.zhaiji.shatter.client.hud;

import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.resources.Identifier;
import net.zhaiji.shatter.Shatter;
import net.zhaiji.shatter.mixin.GuiGraphicsMixin;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * 在实际绘制时把图层与同帧背景混合，兼容反色、物品、文字及第三方管线。
 */
public final class HudOpacity implements GuiElementRenderState {
    private static final ScreenRectangle AREA = new ScreenRectangle(0, 0, 1, 1);
    public static final HudOpacity START = new HudOpacity(0);
    private static TextureTarget background;
    private static GuiRenderState pending;
    private final int color;

    private HudOpacity(double opacity) {
        color = (int) Math.round((1 - opacity) * 255) << 24 | 0xFFFFFF;
    }

    static void draw(GuiGraphicsExtractor graphics, double opacity, Runnable render) {
        GuiRenderState previous = pending;
        pending = ((GuiGraphicsMixin) graphics).shatter$getGuiRenderState();
        try {
            render.run();
            if (pending == null) {
                graphics.nextStratum();
                graphics.submitGuiElementRenderState(new HudOpacity(opacity));
                graphics.nextStratum();
            }
        } finally {
            pending = previous;
        }
    }

    // 直到第一次真实提交才分层；未显示的图层无需复制背景。
    static void begin(GuiRenderState state) {
        if (pending == state) {
            pending = null;
            state.nextStratum();
            state.addGuiElement(START);
            state.nextStratum();
        }
    }

    public static void release() {
        if (background != null) {
            background.destroyBuffers();
            background = null;
        }
    }

    private static final class Background {
        static final RenderPipeline COPY = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath(Shatter.MOD_ID, "pipeline/hud_background"))
                .withVertexShader("core/screenquad")
                .withFragmentShader("core/blit_screen")
                .withSampler("InSampler")
                .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_COLOR))
                .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
                .build();
    }

    public static void copy(RenderTarget target) {
        // 世界背景的alpha可能为零；只取RGB，避免原版GUI着色器丢弃这些像素。
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Shatter HUD background", background.getColorTextureView(), OptionalInt.of(0xFF000000))) {
            pass.setPipeline(Background.COPY);
            RenderSystem.bindDefaultUniforms(pass);
            pass.bindTexture("InSampler", target.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.draw(0, 3);
        }
    }

    @Override
    public ScreenRectangle bounds() {
        return AREA;
    }

    @Override
    @Nullable
    public ScreenRectangle scissorArea() {
        return this == START ? ScreenRectangle.empty() : null;
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI_TEXTURED;
    }

    @Override
    public TextureSetup textureSetup() {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        if (background == null) {
            background = new TextureTarget("Shatter HUD background", target.width, target.height, false);
        } else if (background.width != target.width || background.height != target.height) {
            background.resize(target.width, target.height);
        }
        return TextureSetup.singleTexture(background.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    }

    @Override
    public void buildVertices(VertexConsumer consumer) {
        // 起点使用独立纹理和空裁剪强制前一批次结束，自身不生成网格。
        if (this == START) {
            return;
        }
        WindowRenderState window = Minecraft.getInstance().gameRenderer.getGameRenderState().windowRenderState;
        float width = (float) window.width / window.guiScale;
        float height = (float) window.height / window.guiScale;
        consumer.addVertex(0, 0, 0).setUv(0, 1).setColor(color);
        consumer.addVertex(0, height, 0).setUv(0, 0).setColor(color);
        consumer.addVertex(width, height, 0).setUv(1, 0).setColor(color);
        consumer.addVertex(width, 0, 0).setUv(1, 1).setColor(color);
    }
}
