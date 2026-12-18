package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @WrapMethod(method = "keyPress(JIIII)V")
    public void shatter$keyPress(long window, int key, int scanCode, int action, int modifiers, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, key, scanCode, action, modifiers));
    }

    @WrapMethod(method = "charTyped(JII)V")
    public void shatter$charTyped(long window, int codePoint, int modifiers, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, codePoint, modifiers));
    }
}
