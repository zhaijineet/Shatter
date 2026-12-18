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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Unique
    private Screen shatter$self() {
        return (Screen) (Object) this;
    }

    @WrapMethod(method = {"init(Lnet/minecraft/client/Minecraft;II)V", "resize(Lnet/minecraft/client/Minecraft;II)V"})
    public void shatter$init$resize(Minecraft minecraft, int width, int height, Operation<Void> original) {
        Screen screen = shatter$self();
        // 主菜单直接在自己的投影内绘制通知，内嵌层沿用传入的布局尺寸。
        if (screen instanceof RealmsNotificationsScreen && screen != minecraft.screen && ScaleRuntime.current(minecraft.getWindow()) != null) {
            original.call(minecraft, width, height);
            return;
        }
        GuiMetrics metrics = ScaleRuntime.screen(minecraft, screen);
        ScaleRuntime.layout(minecraft, metrics, () -> original.call(minecraft, metrics.width(), metrics.height()));
    }

    @Inject(method = "renderBlurredBackground(F)V", at = @At("HEAD"), cancellable = true)
    private void shatter$renderBlurredBackground(CallbackInfo callback) {
        if (ScaleRuntime.isBackgroundLayer() && Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen editor
                && !editor.isPreviewing()) {
            callback.cancel();
        }
    }

    // 后台控件即使没有悬停，也可能通过键盘焦点给顶层界面排入提示。
    @Inject(method = "setTooltipForNextRenderPass(Ljava/util/List;Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;Z)V",
            at = @At("HEAD"), cancellable = true)
    private void shatter$setTooltipForNextRenderPass(CallbackInfo callback) {
        if (ScaleRuntime.isBackgroundLayer()) {
            callback.cancel();
        }
    }
}
