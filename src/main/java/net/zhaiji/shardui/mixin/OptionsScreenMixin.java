package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.zhaiji.shardui.client.screen.ScaleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin {
    @Unique
    private ScaleOptions shardui$scaleOptions;

    @ModifyExpressionValue(method = "init", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/layouts/GridLayout;createRowHelper(I)Lnet/minecraft/client/gui/layouts/GridLayout$RowHelper;"),
            require = 0)
    private GridLayout.RowHelper shardui$addScaleOptions(GridLayout.RowHelper rows) {
        this.shardui$scaleOptions = new ScaleOptions(rows);
        return rows;
    }

    @Inject(method = "repositionElements", at = @At("HEAD"), require = 0)
    private void shardui$refreshScaleOptions(CallbackInfo callback) {
        if (this.shardui$scaleOptions != null) {
            this.shardui$scaleOptions.refresh();
        }
    }
}
