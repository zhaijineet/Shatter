package net.zhaiji.shatter.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.ClientHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Stack;

@Mixin(ClientHooks.class)
public interface ClientHooksAccessor {
    @Accessor("guiLayers")
    static Stack<Screen> shatter$getGuiLayers() {
        throw new AssertionError();
    }
}
