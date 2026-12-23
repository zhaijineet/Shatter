package net.zhaiji.shatter.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

public final class HudMeasurement {
    private static final ResourceLocation GUI_ATLAS = ResourceLocation.withDefaultNamespace("textures/atlas/gui.png");
    private static HudMeasurement active;
    private final GuiGraphics graphics;
    private final HudTransform transform;
    private final boolean measuring;
    private ScreenRectangle scissor;
    private int scissorDepth;
    private boolean pushingScissor;
    private boolean onScreen;
    private double left = Double.POSITIVE_INFINITY;
    private double top = Double.POSITIVE_INFINITY;
    private double right = Double.NEGATIVE_INFINITY;
    private double bottom = Double.NEGATIVE_INFINITY;

    private HudMeasurement(GuiGraphics graphics, HudTransform transform, boolean measuring) {
        this.measuring = measuring;
        this.graphics = graphics;
        this.transform = transform;
    }

    @Nullable
    public static HudBox draw(GuiGraphics graphics, HudTransform transform, Runnable render) {
        return apply(graphics, transform, render, true, false).bounds();
    }

    public static void transform(GuiGraphics graphics, HudTransform transform, Runnable render) {
        if (transform.identity()) {
            render.run();
        } else {
            apply(graphics, transform, render, false, false);
        }
    }

    static HudMeasurement apply(GuiGraphics graphics, HudTransform transform, Runnable render, boolean measuring, boolean element) {
        HudMeasurement previous = active;
        HudMeasurement measurement = new HudMeasurement(graphics, transform, measuring);
        if (element && previous != null && previous.graphics == graphics) {
            measurement.scissor = previous.scissor;
        }
        PoseStack pose = graphics.pose();
        boolean transformed = !transform.identity();
        PoseStack.Pose parent = element ? pose.last() : null;
        if (transformed || element) {
            pose.pushPose();
        }
        try {
            active = measurement;
            if (transformed) {
                // 左乘屏幕空间变换，保留Pre监听器的姿态和物品光照法线。
                float scale = (float) transform.scale();
                pose.last().pose().scaleLocal(scale, scale, 1).translateLocal((float) transform.offsetX(), (float) transform.offsetY(), 0);
            }
            if (element) {
                drawElement(render);
            } else {
                render.run();
            }
            return measurement;
        } finally {
            active = previous;
            if (element) {
                // 子元素可能在多次压栈后中断，必须回到容器进入该元素前的栈顶。
                while (!pose.clear() && pose.last() != parent) {
                    pose.popPose();
                }
                while (measurement.scissorDepth-- > 0) {
                    graphics.disableScissor();
                }
            } else if (transformed) {
                pose.popPose();
            }
        }
    }

    private static void drawElement(Runnable render) {
        float[] color = RenderSystem.getShaderColor();
        float red = color[0];
        float green = color[1];
        float blue = color[2];
        float alpha = color[3];
        try {
            render.run();
        } finally {
            if (color[0] != red || color[1] != green || color[2] != blue || color[3] != alpha) {
                RenderSystem.setShaderColor(red, green, blue, alpha);
            }
        }
    }

    static void opacity(GuiGraphics graphics, double opacity, Runnable render) {
        if (opacity <= 0) {
            hide(graphics, render);
        } else if (opacity >= 1) {
            render.run();
        } else {
            HudOpacity.draw(graphics, opacity, render);
        }
    }

    public static void hide(GuiGraphics graphics, Runnable render) {
        // 空裁剪保留图层回调和布局计算，前后分别提交批次，避免裁掉相邻图层。
        graphics.flush();
        graphics.enableScissor(0, 0, 0, 0);
        try {
            render.run();
        } finally {
            try {
                graphics.flush();
            } finally {
                graphics.disableScissor();
            }
        }
    }

    public static float spriteInset(GuiGraphics graphics, TextureAtlasSprite sprite) {
        if (active == null || active.graphics != graphics || active.transform.identity() || !GUI_ATLAS.equals(sprite.atlasLocation())) {
            return 0;
        }
        // 半像素边界可能采到相邻精灵，按图集长边向内留出1/256个纹素。
        return sprite.uvShrinkRatio() / 1024.0F;
    }

    public static ScreenRectangle transformScissor(GuiGraphics graphics, ScreenRectangle rectangle) {
        if (active == null || active.graphics != graphics) {
            return rectangle;
        }
        active.pushingScissor = true;
        HudTransform transform = active.transform;
        if (transform.identity()) {
            return rectangle;
        }
        int left = (int) Math.round(transform.horizontal(rectangle.left()));
        int top = (int) Math.round(transform.vertical(rectangle.top()));
        int right = (int) Math.round(transform.horizontal(rectangle.right()));
        int bottom = (int) Math.round(transform.vertical(rectangle.bottom()));
        return new ScreenRectangle(left, top, right - left, bottom - top);
    }

    public static void scissor(GuiGraphics graphics, @Nullable ScreenRectangle rectangle) {
        if (active != null && active.graphics == graphics) {
            active.scissorDepth += active.pushingScissor ? 1 : -1;
            active.pushingScissor = false;
            active.scissor = rectangle;
        }
    }

    public static void rectangle(GuiGraphics graphics, double left, double top, double right, double bottom, double depth) {
        if (active == null || !active.measuring || active.graphics != graphics || left == right || top == bottom) {
            return;
        }
        Matrix4f matrix = graphics.pose().last().pose();
        double centerX = (left + right) * 0.5;
        double centerY = (top + bottom) * 0.5;
        double positionX = matrix.m00() * centerX + matrix.m10() * centerY + matrix.m20() * depth + matrix.m30();
        double positionY = matrix.m01() * centerX + matrix.m11() * centerY + matrix.m21() * depth + matrix.m31();
        double halfWidth = (Math.abs(matrix.m00() * (right - left)) + Math.abs(matrix.m10() * (bottom - top))) * 0.5;
        double halfHeight = (Math.abs(matrix.m01() * (right - left)) + Math.abs(matrix.m11() * (bottom - top))) * 0.5;
        active.include(positionX - halfWidth, positionY - halfHeight, positionX + halfWidth, positionY + halfHeight);
    }

    private void include(double left, double top, double right, double bottom) {
        if (scissor != null) {
            left = Math.max(left, scissor.left());
            top = Math.max(top, scissor.top());
            right = Math.min(right, scissor.right());
            bottom = Math.min(bottom, scissor.bottom());
        }
        if (left < right && top < bottom && Double.isFinite(left + top + right + bottom)) {
            // 逐个图元判断可见性，不裁掉原始边界，也不把屏幕两侧的空隙算作绘制。
            onScreen = onScreen || HudLayerBounds.onScreen(left, top, right, bottom, graphics.guiWidth(), graphics.guiHeight());
            this.left = Math.min(this.left, left);
            this.top = Math.min(this.top, top);
            this.right = Math.max(this.right, right);
            this.bottom = Math.max(this.bottom, bottom);
        }
    }

    boolean onScreen() {
        return onScreen;
    }

    @Nullable
    HudBox bounds() {
        if (left >= right || top >= bottom) {
            return null;
        }
        return new HudBox(source(left, transform.offsetX()), source(top, transform.offsetY()),
                source(right, transform.offsetX()), source(bottom, transform.offsetY()));
    }

    private double source(double value, double offset) {
        // 消除浮点矩阵反算的微小误差，避免以本帧测量值作为下一帧支点时漂移。
        return Math.rint((value - (float) offset) / (float) transform.scale() * 256) / 256;
    }
}
