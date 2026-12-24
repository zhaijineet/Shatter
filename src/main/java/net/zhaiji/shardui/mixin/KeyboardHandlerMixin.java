package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.zhaiji.shardui.client.event.ClientEventHandler;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @WrapMethod(method = "keyPress(JILnet/minecraft/client/input/KeyEvent;)V")
    public void shardui$keyPress(long window, int action, KeyEvent event, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, action, event));
    }

    // 创造物品栏与配方书的搜索框会吞掉功能键，之后收不到InputEvent.Key。
    @WrapOperation(
            method = "keyPress(JILnet/minecraft/client/input/KeyEvent;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z")
    )
    private boolean shardui$inputShortcut(Screen screen, KeyEvent event, Operation<Boolean> original,
                                           @Local(argsOnly = true) int action) {
        if (action == InputConstants.PRESS && ClientEventHandler.openFromInput(screen, event.key(), event.modifiers())) {
            return true;
        }
        return original.call(screen, event);
    }

    @WrapMethod(method = "charTyped(JLnet/minecraft/client/input/CharacterEvent;)V")
    public void shardui$charTyped(long window, CharacterEvent event, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, event));
    }
}
