package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.renderer.GameRenderer;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @WrapMethod(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V")
    public void shatter$render(DeltaTracker deltaTracker, boolean renderLevel, Operation<Void> original) {
        ScaleRuntime.frame(() -> original.call(deltaTracker, renderLevel));
    }

    @WrapOperation(
            method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
            at = {
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderSavingIndicator(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V")
            },
            require = 2
    )
    public void shatter$render$hud(Gui gui, GuiGraphics graphics, DeltaTracker deltaTracker, Operation<Void> original) {
        ScaleRuntime.drawHud(graphics, () -> original.call(gui, graphics, deltaTracker));
    }

    @WrapOperation(
            method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
            at = {
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderConfusionOverlay(Lnet/minecraft/client/gui/GuiGraphics;F)V"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemActivationAnimation(Lnet/minecraft/client/gui/GuiGraphics;F)V")
            },
            require = 2
    )
    public void shatter$render$effects(GameRenderer renderer, GuiGraphics graphics, float value, Operation<Void> original) {
        ScaleRuntime.drawHud(graphics, () -> original.call(renderer, graphics, value));
    }

    @WrapOperation(
            method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Overlay;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V")
    )
    public void shatter$render$overlay(Overlay overlay, GuiGraphics graphics, int mouseX, int mouseY, float partialTick, Operation<Void> original) {
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        GuiMetrics metrics = ScaleRuntime.screen(minecraft, minecraft.screen);
        if (metrics.scale() == window.getGuiScale()) {
            original.call(overlay, graphics, mouseX, mouseY, partialTick);
            return;
        }
        int cursorX = GuiMetrics.cursor(mouseX, minecraft.mouseHandler.xpos(), metrics.projectionWidth(), window.getScreenWidth());
        int cursorY = GuiMetrics.cursor(mouseY, minecraft.mouseHandler.ypos(), metrics.projectionHeight(), window.getScreenHeight());
        ScaleRuntime.draw(graphics, metrics, () -> original.call(overlay, graphics, cursorX, cursorY, partialTick));
    }

    @WrapOperation(
            method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/toasts/ToastComponent;render(Lnet/minecraft/client/gui/GuiGraphics;)V")
    )
    public void shatter$render$toasts(ToastComponent toasts, GuiGraphics graphics, Operation<Void> original) {
        Minecraft minecraft = Minecraft.getInstance();
        GuiMetrics metrics = minecraft.screen == null && minecraft.getOverlay() == null
                ? ScaleRuntime.hud(minecraft) : ScaleRuntime.screen(minecraft, minecraft.screen);
        ScaleRuntime.draw(graphics, metrics, () -> original.call(toasts, graphics));
    }
}
