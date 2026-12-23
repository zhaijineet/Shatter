package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.zhaiji.shatter.client.event.ClientEventHandler;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @WrapMethod(method = "keyPress(JIIII)V")
    public void shatter$keyPress(long window, int key, int scanCode, int action, int modifiers, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, key, scanCode, action, modifiers));
    }

    // 创造物品栏与配方书的搜索框会吞掉功能键，之后收不到InputEvent.Key。
    @WrapOperation(
            method = "lambda$keyPress$5",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;keyPressed(III)Z"),
            require = 0
    )
    private static boolean shatter$inputShortcut(Screen screen, int key, int scanCode, int modifiers, Operation<Boolean> original,
                                                 @Local(argsOnly = true, ordinal = 0) int action) {
        if (action == InputConstants.PRESS && ClientEventHandler.openFromInput(screen, key, modifiers)) {
            return true;
        }
        return original.call(screen, key, scanCode, modifiers);
    }

    @WrapMethod(method = "charTyped(JII)V")
    public void shatter$charTyped(long window, int codePoint, int modifiers, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, codePoint, modifiers));
    }
}
