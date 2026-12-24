package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Style;
import net.zhaiji.shardui.client.hud.HudChat;
import net.zhaiji.shardui.client.hud.HudMeasurement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import javax.annotation.Nullable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @WrapOperation(
            method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V")
    )
    private void shardui$renderChat(ChatComponent chat, GuiGraphics graphics, int ticks, int mouseX, int mouseY, boolean focused,
                                    Operation<Void> original) {
        HudChat view = HudChat.at(mouseX, mouseY);
        if (view == null) {
            HudMeasurement.hide(graphics, () -> original.call(chat, graphics, ticks, mouseX, mouseY, focused));
            return;
        }
        int cursorX = (int) Math.floor(view.mouseX());
        int cursorY = (int) Math.floor(view.mouseY());
        view.draw(graphics, () -> original.call(chat, graphics, ticks, cursorX, cursorY, focused));
    }

    @Nullable
    @WrapOperation(
            method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;getMessageTagAt(DD)Lnet/minecraft/client/GuiMessageTag;")
    )
    private GuiMessageTag shardui$messageTag(ChatComponent chat, double mouseX, double mouseY, Operation<GuiMessageTag> original) {
        HudChat view = HudChat.at(mouseX, mouseY);
        return view == null ? null : original.call(chat, view.mouseX(), view.inputY());
    }

    @Nullable
    @WrapOperation(
            method = "getComponentStyleAt",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;getClickedComponentStyleAt(DD)Lnet/minecraft/network/chat/Style;")
    )
    private Style shardui$messageStyle(ChatComponent chat, double mouseX, double mouseY, Operation<Style> original) {
        HudChat view = HudChat.at(mouseX, mouseY);
        return view == null ? null : original.call(chat, view.mouseX(), view.inputY());
    }

    @WrapOperation(
            method = "mouseClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;handleChatQueueClicked(DD)Z")
    )
    private boolean shardui$clickQueue(ChatComponent chat, double mouseX, double mouseY, Operation<Boolean> original) {
        HudChat view = HudChat.at(mouseX, mouseY);
        // 原版队列贴着屏幕左边，只检查了右边界。
        return view != null && view.mouseX() >= 0 && original.call(chat, view.mouseX(), view.inputY());
    }
}
