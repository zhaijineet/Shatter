package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.zhaiji.shardui.client.scale.GuiMetrics;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @WrapMethod(method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V")
    private void shardui$setScreen(Screen screen, Operation<Void> original) {
        Minecraft minecraft = (Minecraft) (Object) this;
        Screen previous = minecraft.screen;
        original.call(screen);
        ScaleRuntime.restoreParent(minecraft, previous);
    }

    @WrapOperation(method = "resizeGui()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;resize(II)V"))
    private void shardui$resizeGui(Screen screen, int width, int height, Operation<Void> original) {
        Minecraft minecraft = (Minecraft) (Object) this;
        GuiMetrics metrics = ScaleRuntime.screen(minecraft, screen);
        ScaleRuntime.layout(minecraft, metrics, () -> original.call(screen, metrics.width(), metrics.height()));
    }

    @WrapOperation(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;tick()V"))
    private void shardui$tick(Screen screen, Operation<Void> original) {
        ScaleRuntime.input((Minecraft) (Object) this, () -> original.call(screen));
    }
}
