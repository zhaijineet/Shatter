package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.ScreenArea;
import net.zhaiji.shatter.client.hud.HudMeasurement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiRenderState.class)
public abstract class GuiRenderStateMixin {
    @ModifyExpressionValue(
            method = "findAppropriateNode",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/ScreenArea;bounds()Lnet/minecraft/client/gui/navigation/ScreenRectangle;")
    )
    private ScreenRectangle shatter$measure(ScreenRectangle bounds, ScreenArea area) {
        return HudMeasurement.submitted((GuiRenderState) (Object) this, area, bounds);
    }
}
