package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiExtractorMixin {
    @WrapMethod(method = "containsPointInScissor(II)Z")
    private boolean shatter$containsPointInScissor(int x, int y, Operation<Boolean> original) {
        float scale = ScaleRuntime.projectionScale();
        if (scale == 1.0F || x == Integer.MAX_VALUE || y == Integer.MAX_VALUE) {
            return original.call(x, y);
        }
        return original.call((int) Math.floor(x * scale), (int) Math.floor(y * scale));
    }

    @Inject(method = "extractDeferredElements", at = @At("HEAD"), cancellable = true)
    private void shatter$deferredElements(CallbackInfo callback) {
        if (ScaleRuntime.isBackgroundLayer()) {
            callback.cancel();
        }
    }
}
