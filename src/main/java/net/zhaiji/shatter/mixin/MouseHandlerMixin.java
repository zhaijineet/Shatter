package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    // 原版绝对坐标与拖动增量共用这两个换算入口。
    @ModifyReturnValue(method = "getScaledXPos(Lcom/mojang/blaze3d/platform/Window;D)D", at = @At("RETURN"))
    private static double shatter$inputX(double original, Window window, double position) {
        GuiMetrics metrics = ScaleRuntime.current(window);
        return metrics == null || metrics.scale() == ScaleRuntime.nativeScale(window) || window.getScreenWidth() <= 0
                ? original : position * metrics.projectionWidth() / window.getScreenWidth();
    }

    @ModifyReturnValue(method = "getScaledYPos(Lcom/mojang/blaze3d/platform/Window;D)D", at = @At("RETURN"))
    private static double shatter$inputY(double original, Window window, double position) {
        GuiMetrics metrics = ScaleRuntime.current(window);
        return metrics == null || metrics.scale() == ScaleRuntime.nativeScale(window) || window.getScreenHeight() <= 0
                ? original : position * metrics.projectionHeight() / window.getScreenHeight();
    }

    @WrapMethod(method = "onButton(JLnet/minecraft/client/input/MouseButtonInfo;I)V")
    private void shatter$onButton(long window, MouseButtonInfo button, int action, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, button, action));
    }

    @WrapMethod(method = "onScroll(JDD)V")
    private void shatter$onScroll(long window, double horizontal, double vertical, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, horizontal, vertical));
    }

    @WrapMethod(method = "handleAccumulatedMovement()V")
    private void shatter$handleAccumulatedMovement(Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call());
    }
}
