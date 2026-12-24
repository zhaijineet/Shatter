package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.Window;
import net.zhaiji.shardui.client.scale.GuiMetrics;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Window.class, priority = 900)
public abstract class WindowMixin {
    @Unique
    private Window shardui$self() {
        return (Window) (Object) this;
    }

    @WrapMethod(method = "setGuiScale(D)V")
    public void shardui$setGuiScale(double scale, Operation<Void> original) {
        original.call(ScaleRuntime.externalScale(shardui$self(), scale));
    }

    @ModifyReturnValue(
            method = "getGuiScale()D",
            at = @At("RETURN")
    )
    public double shardui$getGuiScale(double original) {
        GuiMetrics metrics = ScaleRuntime.current(shardui$self());
        return metrics == null ? original : metrics.scale();
    }

    @ModifyReturnValue(
            method = "getGuiScaledWidth()I",
            at = @At("RETURN")
    )
    public int shardui$getGuiScaledWidth(int original) {
        GuiMetrics metrics = ScaleRuntime.current(shardui$self());
        return metrics == null ? original : metrics.width();
    }

    @ModifyReturnValue(
            method = "getGuiScaledHeight()I",
            at = @At("RETURN")
    )
    public int shardui$getGuiScaledHeight(int original) {
        GuiMetrics metrics = ScaleRuntime.current(shardui$self());
        return metrics == null ? original : metrics.height();
    }
}
