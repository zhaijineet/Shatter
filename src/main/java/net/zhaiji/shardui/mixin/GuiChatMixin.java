package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Gui;
import net.zhaiji.shardui.client.hud.HudChat;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Gui.class)
public abstract class GuiChatMixin {
    @WrapOperation(
            method = "extractChat",
            at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;translate(FF)Lorg/joml/Matrix3x2f;")
    )
    private Matrix3x2f shardui$chatPosition(Matrix3x2fStack pose, float horizontal, float vertical, Operation<Matrix3x2f> original) {
        // ChatScreen直接画消息，不会再次触发NeoForge的聊天位置事件。
        HudChat.position(horizontal, vertical);
        return original.call(pose, horizontal, vertical);
    }
}
