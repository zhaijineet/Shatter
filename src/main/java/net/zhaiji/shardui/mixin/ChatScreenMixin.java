package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.zhaiji.shardui.client.hud.HudChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @WrapOperation(
            method = "extractRenderState",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V")
    )
    private void shardui$renderChat(ChatComponent chat, GuiGraphicsExtractor graphics, Font font, int ticks, int mouseX, int mouseY,
                                    ChatComponent.DisplayMode mode, boolean insertions, Operation<Void> original) {
        HudChat view = HudChat.current();
        if (view != null) {
            view.draw(graphics, () -> original.call(chat, graphics, font, ticks, mouseX, mouseY, mode, insertions));
        }
    }

    @WrapOperation(
            method = "mouseClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;captureClickableText(Lnet/minecraft/client/gui/ActiveTextCollector;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V")
    )
    private void shardui$clickChat(ChatComponent chat, ActiveTextCollector collector, int screenHeight, int ticks,
                                   ChatComponent.DisplayMode mode, Operation<Void> original) {
        HudChat view = HudChat.current();
        if (view != null) {
            original.call(chat, collector, view.prepareClick(collector, screenHeight), ticks, mode);
        }
    }
}
