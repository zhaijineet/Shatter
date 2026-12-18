package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.zhaiji.shatter.client.screen.ScaleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin {
    @Unique
    private ScaleOptions shatter$scaleOptions;

    @ModifyExpressionValue(method = "init", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/layouts/GridLayout;createRowHelper(I)Lnet/minecraft/client/gui/layouts/GridLayout$RowHelper;"),
            require = 0)
    private GridLayout.RowHelper shatter$addScaleOptions(GridLayout.RowHelper rows) {
        this.shatter$scaleOptions = new ScaleOptions(rows);
        return rows;
    }

    @Inject(method = "repositionElements", at = @At("HEAD"), require = 0)
    private void shatter$refreshScaleOptions(CallbackInfo callback) {
        if (this.shatter$scaleOptions != null) {
            this.shatter$scaleOptions.refresh();
        }
    }
}
