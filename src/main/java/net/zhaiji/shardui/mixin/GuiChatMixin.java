package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Gui;
import net.zhaiji.shardui.client.hud.HudChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Gui.class)
public abstract class GuiChatMixin {
    @WrapOperation(
            method = "renderChat",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V"),
            require = 0
    )
    private void shardui$chatPosition(PoseStack pose, double horizontal, double vertical, double depth, Operation<Void> original) {
        // ChatScreen直接画消息，不会再次触发NeoForge的聊天位置事件。
        HudChat.position(horizontal, vertical);
        original.call(pose, horizontal, vertical, depth);
    }
}
