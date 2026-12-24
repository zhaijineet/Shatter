package net.zhaiji.shardui.mixin;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChatScreen.class)
public interface ChatScreenAccessor {
    @Accessor("historyPos")
    int shardui$getHistoryPosition();

    @Accessor("historyPos")
    void shardui$setHistoryPosition(int position);

    @Accessor("commandSuggestions")
    CommandSuggestions shardui$getCommandSuggestions();
}
