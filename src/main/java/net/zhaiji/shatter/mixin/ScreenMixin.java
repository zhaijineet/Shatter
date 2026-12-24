package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import net.zhaiji.shatter.client.screen.ScaleAdjustmentScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
    @WrapMethod(method = {"init(II)V", "resize(II)V"})
    private void shatter$init$resize(int width, int height, Operation<Void> original) {
        Minecraft minecraft = Minecraft.getInstance();
        Screen screen = (Screen) (Object) this;
        // 主菜单直接在自己的投影内绘制通知，内嵌层沿用传入的布局尺寸。
        if (screen instanceof RealmsNotificationsScreen && screen != minecraft.screen && ScaleRuntime.current(minecraft.getWindow()) != null) {
            original.call(width, height);
            return;
        }
        GuiMetrics metrics = ScaleRuntime.screen(minecraft, screen);
        ScaleRuntime.layout(minecraft, metrics, () -> original.call(metrics.width(), metrics.height()));
    }

    @Inject(method = "extractBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void shatter$extractBlurredBackground(CallbackInfo callback) {
        if (ScaleRuntime.isBackgroundLayer() && Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen editor
                && !editor.isPreviewing()) {
            callback.cancel();
        }
    }
}
