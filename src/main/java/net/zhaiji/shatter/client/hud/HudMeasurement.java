package net.zhaiji.shatter.client.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.client.renderer.state.gui.ScreenArea;
import net.minecraft.client.renderer.state.gui.TiledBlitRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import net.zhaiji.shatter.mixin.GuiGraphicsMixin;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix3x2fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class HudMeasurement {
    private static final Identifier GUI_ATLAS = Identifier.withDefaultNamespace("textures/atlas/gui.png");
    private static HudMeasurement active;
    private static GuiRenderState hidden;
    private final GuiGraphicsExtractor graphics;
    private final GuiRenderState state;
    private final HudTransform transform;
    private final boolean measuring;
    private final float projection;
    private CaptureScissors captureScissors;
    private int scissorDepth;
    private boolean onScreen;
    private boolean fullScreen;
    private double left = Double.POSITIVE_INFINITY;
    private double top = Double.POSITIVE_INFINITY;
    private double right = Double.NEGATIVE_INFINITY;
    private double bottom = Double.NEGATIVE_INFINITY;

    private HudMeasurement(GuiGraphicsExtractor graphics, HudTransform transform, boolean measuring) {
        this.measuring = measuring;
        this.graphics = graphics;
        this.state = ((GuiGraphicsMixin) graphics).shatter$getGuiRenderState();
        this.transform = transform;
        this.projection = ScaleRuntime.projectionScale();
    }

    @Nullable
    public static HudBox draw(GuiGraphicsExtractor graphics, HudTransform transform, Runnable render) {
        return apply(graphics, transform, render, true, false).bounds();
    }

    public static void transform(GuiGraphicsExtractor graphics, HudTransform transform, Runnable render) {
        if (transform.identity()) {
            render.run();
        } else {
            apply(graphics, transform, render, false, false);
        }
    }

    static HudMeasurement apply(GuiGraphicsExtractor graphics, HudTransform transform, Runnable render, boolean measuring, boolean element) {
        HudMeasurement measurement = new HudMeasurement(graphics, transform, measuring);
        measurement.run(render, element);
        return measurement;
    }

    static HudMeasurement captureHidden(GuiGraphicsExtractor graphics, HudTransform transform, Runnable render, boolean element) {
        HudMeasurement measurement = new HudMeasurement(graphics, transform, true);
        measurement.captureScissors = new CaptureScissors(graphics.peekScissorStack());
        hide(graphics, () -> measurement.run(render, element));
        return measurement;
    }

    private void run(Runnable render, boolean element) {
        HudMeasurement previous = active;
        Matrix3x2fStack parent = graphics.pose();
        boolean transformed = !transform.identity();
        if (element) {
            // JOML不公开栈深度，子元素中断后直接恢复容器的整条栈。
            Matrix3x2fStack isolated = new Matrix3x2fStack(16);
            isolated.set(parent);
            ((GuiGraphicsMixin) graphics).shatter$setPose(isolated);
        } else if (transformed) {
            parent.pushMatrix();
        }
        try {
            active = this;
            if (transformed) {
                // 保留容器和Pre已有姿态，平移量从HUD坐标换算到原版投影。
                graphics.pose().scaleLocal((float) transform.scale()).translateLocal(
                        (float) (transform.offsetX() * projection), (float) (transform.offsetY() * projection));
            }
            render.run();
        } finally {
            if (element) {
                ((GuiGraphicsMixin) graphics).shatter$setPose(parent);
            } else if (transformed) {
                parent.popMatrix();
            }
            try {
                if (element || captureScissors != null) {
                    while (scissorDepth > 0) {
                        graphics.disableScissor();
                    }
                }
            } finally {
                active = previous;
            }
        }
    }

    static void opacity(GuiGraphicsExtractor graphics, double opacity, Runnable render) {
        if (opacity <= 0) {
            hide(graphics, render);
        } else if (opacity >= 1) {
            render.run();
        } else {
            HudOpacity.draw(graphics, opacity, render);
        }
    }

    public static void hide(GuiGraphicsExtractor graphics, Runnable render) {
        // 保留回调和原版布局计算，只丢弃当前提取器对应的绘制提交。
        GuiRenderState previous = hidden;
        hidden = ((GuiGraphicsMixin) graphics).shatter$getGuiRenderState();
        try {
            render.run();
        } finally {
            hidden = previous;
        }
    }

    @Nullable
    public static Matrix3x2f picturePose() {
        return active == null || active.transform.identity() ? null : new Matrix3x2f(active.graphics.pose());
    }

    public static float spriteInset(GuiGraphicsExtractor graphics, TextureAtlasSprite sprite) {
        if (active == null || active.graphics != graphics || active.transform.identity() || !GUI_ATLAS.equals(sprite.atlasLocation())) {
            return 0;
        }
        return Math.min((sprite.getU1() - sprite.getU0()) / sprite.contents().width(),
                (sprite.getV1() - sprite.getV0()) / sprite.contents().height()) / 256;
    }

    public static void pushScissor(GuiGraphicsExtractor graphics, ScreenRectangle rectangle) {
        if (active != null && active.graphics == graphics) {
            active.scissorDepth++;
            if (active.captureScissors != null) {
                active.captureScissors.push(rectangle);
            }
        }
    }

    public static void popScissor(GuiGraphicsExtractor graphics) {
        if (active != null && active.graphics == graphics) {
            active.scissorDepth--;
            if (active.captureScissors != null) {
                active.captureScissors.pop();
            }
        }
    }

    static final class CaptureScissors {
        private final List<ScreenRectangle> stack = new ArrayList<>();

        CaptureScissors(@Nullable ScreenRectangle parent) {
            stack.add(parent);
        }

        ScreenRectangle push(ScreenRectangle rectangle) {
            ScreenRectangle parent = stack.getLast();
            ScreenRectangle clip = parent == null ? rectangle : Objects.requireNonNullElse(parent.intersection(rectangle), ScreenRectangle.empty());
            stack.add(clip);
            return clip;
        }

        @Nullable
        ScreenRectangle pop() {
            if (stack.size() > 1) {
                stack.removeLast();
            }
            return stack.getLast();
        }
    }

    @Nullable
    public static ScreenRectangle submitted(GuiRenderState state, ScreenArea area, @Nullable ScreenRectangle bounds) {
        if (bounds != null && !(area instanceof HudOpacity)) {
            if (active != null && active.state == state && active.measuring && (hidden != state || active.captureScissors != null)) {
                active.measure(area, bounds);
            }
            if (hidden != state) {
                HudOpacity.include(state, bounds);
            }
        }
        return hidden == state ? null : bounds;
    }

    private void measure(ScreenArea area, ScreenRectangle bounds) {
        // 原版bounds已按整数投影取整。精细变换使用原始几何，避免反算后支点逐帧漂移。
        switch (area) {
            case BlitRenderState image -> {
                if (image.color() >>> 24 != 0) {
                    rectangle(image.pose(), image.x0(), image.y0(), image.x1(), image.y1(), image.scissorArea());
                }
            }
            case TiledBlitRenderState tile -> {
                if (tile.color() >>> 24 != 0) {
                    rectangle(tile.pose(), tile.x0(), tile.y0(), tile.x1(), tile.y1(), tile.scissorArea());
                }
            }
            case ColoredRectangleRenderState fill -> {
                if ((fill.col1() | fill.col2()) >>> 24 != 0) {
                    rectangle(fill.pose(), fill.x0(), fill.y0(), fill.x1(), fill.y1(), fill.scissorArea());
                }
            }
            case GuiItemRenderState item -> {
                ScreenRectangle oversized = item.oversizedItemBounds();
                if (oversized == null) {
                    rectangle(item.pose(), item.x(), item.y(), item.x() + 16, item.y() + 16, item.scissorArea());
                } else {
                    rectangle(item.pose(), oversized.left(), oversized.top(), oversized.right(), oversized.bottom(), item.scissorArea());
                }
            }
            case GuiTextRenderState text -> {
                ScreenRectangle textBounds = text.ensurePrepared().bounds();
                if (textBounds != null) {
                    rectangle(text.pose, textBounds.left(), textBounds.top(), textBounds.right(), textBounds.bottom(), text.scissor);
                }
            }
            case PictureInPictureRenderState picture ->
                    rectangle(picture.pose(), picture.x0(), picture.y0(), picture.x1(), picture.y1(), picture.scissorArea());
            default -> include(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), null);
        }
    }

    private void rectangle(Matrix3x2fc matrix, double left, double top, double right, double bottom, @Nullable ScreenRectangle scissor) {
        if (left == right || top == bottom) {
            return;
        }
        double centerX = (left + right) * 0.5;
        double centerY = (top + bottom) * 0.5;
        double positionX = matrix.m00() * centerX + matrix.m10() * centerY + matrix.m20();
        double positionY = matrix.m01() * centerX + matrix.m11() * centerY + matrix.m21();
        double halfWidth = (Math.abs(matrix.m00() * (right - left)) + Math.abs(matrix.m10() * (bottom - top))) * 0.5;
        double halfHeight = (Math.abs(matrix.m01() * (right - left)) + Math.abs(matrix.m11() * (bottom - top))) * 0.5;
        include(positionX - halfWidth, positionY - halfHeight, positionX + halfWidth, positionY + halfHeight, scissor);
    }

    private void include(double left, double top, double right, double bottom, @Nullable ScreenRectangle scissor) {
        if (captureScissors != null && scissor == null) {
            scissor = captureScissors.stack.getLast();
        }
        if (scissor != null) {
            left = Math.max(left, scissor.left());
            top = Math.max(top, scissor.top());
            right = Math.min(right, scissor.right());
            bottom = Math.min(bottom, scissor.bottom());
        }
        if (left < right && top < bottom && Double.isFinite(left + top + right + bottom)) {
            onScreen = onScreen || HudLayerBounds.onScreen(left / projection, top / projection, right / projection, bottom / projection,
                    graphics.guiWidth(), graphics.guiHeight());
            // 分散在四角的文字和图表并不是遮罩，只检查单次绘制的覆盖范围。
            if (!fullScreen && source(left, transform.offsetX()) <= 1 && source(top, transform.offsetY()) <= 1) {
                fullScreen = source(right, transform.offsetX()) >= graphics.guiWidth() - 1
                        && source(bottom, transform.offsetY()) >= graphics.guiHeight() - 1;
            }
            this.left = Math.min(this.left, left);
            this.top = Math.min(this.top, top);
            this.right = Math.max(this.right, right);
            this.bottom = Math.max(this.bottom, bottom);
        }
    }

    boolean fullScreen() {
        return fullScreen;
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
        return Math.rint((value - (float) (offset * projection)) / projection / (float) transform.scale() * 256) / 256;
    }
}
