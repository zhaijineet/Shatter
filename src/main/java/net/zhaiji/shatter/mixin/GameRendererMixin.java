package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.renderer.GameRenderer;
import net.zhaiji.shatter.client.hud.BuiltinHud;
import net.zhaiji.shatter.client.hud.HudLayers;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @WrapMethod(method = {"extract(Lnet/minecraft/client/DeltaTracker;Z)V", "render(Lnet/minecraft/client/DeltaTracker;Z)V"})
    private void shatter$frame(DeltaTracker deltaTracker, boolean advanceGameTime, Operation<Void> original) {
        ScaleRuntime.frame(() -> original.call(deltaTracker, advanceGameTime));
    }

    @WrapMethod(method = "extractGui")
    private void shatter$extractGui(DeltaTracker deltaTracker, boolean shouldRenderLevel, boolean resourcesLoaded, Operation<Void> original) {
        HudLayers.extractGui(() -> original.call(deltaTracker, shouldRenderLevel, resourcesLoaded));
    }

    @WrapOperation(
            method = "extractGui",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V")
    )
    private void shatter$hud(Gui gui, GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, Operation<Void> original) {
        ScaleRuntime.drawHud(graphics, () -> original.call(gui, graphics, deltaTracker));
    }

    @WrapOperation(
            method = "extractGui",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractSavingIndicator(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V")
    )
    private void shatter$saving(Gui gui, GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, Operation<Void> original) {
        HudLayers.lateLayer(BuiltinHud.SAVING_INDICATOR, graphics, () -> original.call(gui, graphics, deltaTracker));
    }

    @WrapOperation(
            method = "extractGui",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractDebugOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V")
    )
    private void shatter$debug(Gui gui, GuiGraphicsExtractor graphics, Operation<Void> original) {
        HudLayers.lateLayer(BuiltinHud.DEBUG_OVERLAY, graphics, () -> original.call(gui, graphics));
    }

    @WrapOperation(
            method = "extractGui",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Overlay;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V")
    )
    private void shatter$overlay(Overlay overlay, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, Operation<Void> original) {
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        GuiMetrics metrics = ScaleRuntime.screen(minecraft, minecraft.screen);
        if (metrics.scale() == ScaleRuntime.nativeScale(window)) {
            original.call(overlay, graphics, mouseX, mouseY, partialTick);
            return;
        }
        int cursorX = GuiMetrics.cursor(mouseX, minecraft.mouseHandler.xpos(), metrics.projectionWidth(), window.getScreenWidth());
        int cursorY = GuiMetrics.cursor(mouseY, minecraft.mouseHandler.ypos(), metrics.projectionHeight(), window.getScreenHeight());
        ScaleRuntime.draw(graphics, metrics, () -> original.call(overlay, graphics, cursorX, cursorY, partialTick));
    }

    @WrapOperation(
            method = "extractGui",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/toasts/ToastManager;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V")
    )
    private void shatter$toasts(ToastManager toasts, GuiGraphicsExtractor graphics, Operation<Void> original) {
        Minecraft minecraft = Minecraft.getInstance();
        GuiMetrics metrics = minecraft.screen == null && minecraft.getOverlay() == null
                ? ScaleRuntime.hud(minecraft) : ScaleRuntime.screen(minecraft, minecraft.screen);
        ScaleRuntime.draw(graphics, metrics, () -> original.call(toasts, graphics));
    }
}
