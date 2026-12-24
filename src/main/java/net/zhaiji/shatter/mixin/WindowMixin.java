package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.Window;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Window.class, priority = 900)
public abstract class WindowMixin {
    @ModifyReturnValue(method = "getGuiScaledWidth()I", at = @At("RETURN"))
    private int shatter$getGuiScaledWidth(int original) {
        GuiMetrics metrics = ScaleRuntime.current((Window) (Object) this);
        return metrics == null ? original : metrics.width();
    }

    @ModifyReturnValue(method = "getGuiScaledHeight()I", at = @At("RETURN"))
    private int shatter$getGuiScaledHeight(int original) {
        GuiMetrics metrics = ScaleRuntime.current((Window) (Object) this);
        return metrics == null ? original : metrics.height();
    }
}
