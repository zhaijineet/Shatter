package net.zhaiji.shardui.client.hud;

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
import net.zhaiji.shardui.ShardUI;
import net.zhaiji.shardui.mixin.GuiGraphicsMixin;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * 在实际绘制时把图层与同帧背景混合，兼容反色、物品、文字及第三方管线。
 */
public final class HudOpacity implements GuiElementRenderState {
    private static final ScreenRectangle AREA = new ScreenRectangle(0, 0, 1, 1);
    private static TextureTarget background;
    private static boolean initializeAlpha;
    private static HudOpacity pending;
    private final GuiRenderState state;
    private final int color;
    private final boolean start;
    private ScreenRectangle region;

    private HudOpacity(GuiRenderState state, int color, boolean start) {
        this.state = state;
        this.color = color;
        this.start = start;
    }

    public boolean start() {
        return start;
    }

    static void draw(GuiGraphicsExtractor graphics, double opacity, Runnable render) {
        HudOpacity previous = pending;
        GuiRenderState state = ((GuiGraphicsMixin) graphics).shardui$getGuiRenderState();
        HudOpacity marker = new HudOpacity(state, 0, true);
        pending = marker;
        try {
            render.run();
            if (marker.region != null) {
                int alpha = Math.clamp(Math.round((1 - opacity) * 255), 1, 254);
                HudOpacity blend = new HudOpacity(state, alpha << 24 | 0xFFFFFF, false);
                blend.region = marker.region;
                graphics.nextStratum();
                graphics.submitGuiElementRenderState(blend);
                graphics.nextStratum();
            }
        } finally {
            pending = previous;
        }
    }

    // 直到第一次真实提交才分层；未显示的图层无需复制背景。
    static void include(GuiRenderState state, ScreenRectangle bounds) {
        if (pending == null || pending.state != state) {
            return;
        }
        if (pending.region == null) {
            pending.region = bounds;
            state.nextStratum();
            state.addGuiElement(pending);
            state.nextStratum();
        } else {
            ScreenRectangle region = pending.region;
            if (!region.encompasses(bounds)) {
                int left = Math.min(region.left(), bounds.left());
                int top = Math.min(region.top(), bounds.top());
                pending.region = new ScreenRectangle(left, top, Math.max(region.right(), bounds.right()) - left,
                        Math.max(region.bottom(), bounds.bottom()) - top);
            }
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
                .withLocation(Identifier.fromNamespaceAndPath(ShardUI.MOD_ID, "pipeline/hud_background"))
                .withVertexShader("core/screenquad")
                .withFragmentShader("core/blit_screen")
                .withSampler("InSampler")
                .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_COLOR))
                .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
                .build();
    }

    public void copy(RenderTarget target) {
        ScreenRectangle clip = clip();
        int scale = Minecraft.getInstance().gameRenderer.getGameRenderState().windowRenderState.guiScale;
        int left = Math.clamp((long) clip.left() * scale, 0, target.width);
        int right = Math.clamp((long) clip.right() * scale, left, target.width);
        int top = Math.clamp((long) clip.top() * scale, 0, target.height);
        int bottom = Math.clamp((long) clip.bottom() * scale, top, target.height);
        if (right == left || bottom == top) {
            return;
        }
        // 世界背景的alpha可能为零；只取RGB，避免原版GUI着色器丢弃这些像素。
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "ShardUI HUD background", background.getColorTextureView(), initializeAlpha ? OptionalInt.of(0xFF000000) : OptionalInt.empty())) {
            initializeAlpha = false;
            pass.enableScissor(left, target.height - bottom, right - left, bottom - top);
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

    private ScreenRectangle clip() {
        // 文字阴影、物品边缘和分数缩放可能超出取整后的提交边界。
        return new ScreenRectangle(region.left() - 2, region.top() - 2, region.width() + 4, region.height() + 4);
    }

    @Override
    @Nullable
    public ScreenRectangle scissorArea() {
        return start ? ScreenRectangle.empty() : clip();
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI_TEXTURED;
    }

    @Override
    public TextureSetup textureSetup() {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        if (background == null) {
            background = new TextureTarget("ShardUI HUD background", target.width, target.height, false);
            initializeAlpha = true;
        } else if (background.width != target.width || background.height != target.height) {
            background.resize(target.width, target.height);
            initializeAlpha = true;
        }
        return TextureSetup.singleTexture(background.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    }

    @Override
    public void buildVertices(VertexConsumer consumer) {
        // 起点使用独立纹理和空裁剪强制前一批次结束，自身不生成网格。
        if (start) {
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
