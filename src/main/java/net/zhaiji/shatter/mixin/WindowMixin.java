package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.Window;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Window.class, priority = 900)
public abstract class WindowMixin {
    @Unique
    private Window shatter$self() {
        return (Window) (Object) this;
    }

    @WrapMethod(method = "setGuiScale(D)V")
    public void shatter$setGuiScale(double scale, Operation<Void> original) {
        original.call(ScaleRuntime.externalScale(shatter$self(), scale));
    }

    @ModifyReturnValue(
            method = "getGuiScale()D",
            at = @At("RETURN")
    )
    public double shatter$getGuiScale(double original) {
        GuiMetrics metrics = ScaleRuntime.current(shatter$self());
        return metrics == null ? original : metrics.scale();
    }

    @ModifyReturnValue(
            method = "getGuiScaledWidth()I",
            at = @At("RETURN")
    )
    public int shatter$getGuiScaledWidth(int original) {
        GuiMetrics metrics = ScaleRuntime.current(shatter$self());
        return metrics == null ? original : metrics.width();
    }

    @ModifyReturnValue(
            method = "getGuiScaledHeight()I",
            at = @At("RETURN")
    )
    public int shatter$getGuiScaledHeight(int original) {
        GuiMetrics metrics = ScaleRuntime.current(shatter$self());
        return metrics == null ? original : metrics.height();
    }
}
