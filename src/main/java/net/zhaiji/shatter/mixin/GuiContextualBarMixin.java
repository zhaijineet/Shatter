package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.ContextualBarRenderer;
import net.minecraft.client.gui.contextualbar.ExperienceBarRenderer;
import net.minecraft.client.gui.contextualbar.JumpableVehicleBarRenderer;
import net.minecraft.client.gui.contextualbar.LocatorBarRenderer;
import net.minecraft.resources.Identifier;
import net.zhaiji.shatter.api.client.HudElements;
import net.zhaiji.shatter.client.hud.BuiltinHud;
import net.zhaiji.shatter.client.hud.HudLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Gui.class)
public abstract class GuiContextualBarMixin {
    @WrapOperation(
            method = "extractContextualInfoBarBackground",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBarRenderer;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V")
    )
    private void shatter$extractBar(ContextualBarRenderer renderer, GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, Operation<Void> original) {
        // 按原版已选中的绘制器分派，避免重复推断骑乘、经验和定位栏的显示优先级。
        Identifier element = switch (renderer) {
            case ExperienceBarRenderer experience -> BuiltinHud.EXPERIENCE_BAR;
            case JumpableVehicleBarRenderer jump -> BuiltinHud.JUMP_METER;
            case LocatorBarRenderer locator -> BuiltinHud.LOCATOR_BAR;
            default -> null;
        };
        if (element == null || !HudLayers.active(graphics)) {
            original.call(renderer, graphics, deltaTracker);
            return;
        }
        HudElements.render(element, graphics, () -> original.call(renderer, graphics, deltaTracker));
    }
}
