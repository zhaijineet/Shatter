package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.neoforged.neoforge.client.gui.GuiLayer;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import net.zhaiji.shatter.client.hud.HudCapture;
import net.zhaiji.shatter.client.hud.HudLayers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(GuiLayerManager.class)
public abstract class GuiLayerManagerMixin {
    @Shadow @Final private List<GuiLayerManager.NamedLayer> layers;
    @Unique private boolean shatter$mainHud;

    @Inject(method = "initModdedLayers", at = @At("RETURN"))
    private void shatter$collectLayers(CallbackInfo callback) {
        shatter$mainHud = true;
        HudLayers.register(layers);
    }

    @WrapMethod(method = "render")
    private void shatter$frame(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, Operation<Void> original) {
        if (!shatter$mainHud) {
            original.call(graphics, deltaTracker);
            return;
        }
        HudLayers.frame(graphics, layers, () -> original.call(graphics, deltaTracker));
    }

    @Inject(method = "renderInner", at = @At("RETURN"))
    private void shatter$captureHint(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo callback) {
        if (shatter$mainHud && HudCapture.active()) {
            HudCapture.renderHint(graphics);
        }
    }

    @WrapOperation(
            method = "renderInner",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/gui/GuiLayer;render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V")
    )
    private void shatter$renderLayer(GuiLayer layer, GuiGraphicsExtractor graphics, DeltaTracker deltaTracker,
                                     Operation<Void> original, @Local GuiLayerManager.NamedLayer namedLayer) {
        if (shatter$mainHud && HudLayers.active(graphics)) {
            HudLayers.render(namedLayer.name(), () -> original.call(layer, graphics, deltaTracker));
        } else {
            original.call(layer, graphics, deltaTracker);
        }
    }
}
