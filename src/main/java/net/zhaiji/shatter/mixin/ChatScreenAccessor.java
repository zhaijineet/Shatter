package net.zhaiji.shatter.mixin;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChatScreen.class)
public interface ChatScreenAccessor {
    @Accessor("historyPos")
    int shatter$getHistoryPosition();

    @Accessor("historyPos")
    void shatter$setHistoryPosition(int position);

    @Accessor("commandSuggestions")
    CommandSuggestions shatter$getCommandSuggestions();
}
