package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess")
public abstract class ChatTagMixin {
    @Shadow @Final private GuiGraphicsExtractor graphics;

    @WrapOperation(
            method = "updateLocalMousePos",
            at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2f;transformPosition(FFLorg/joml/Vector2f;)Lorg/joml/Vector2f;")
    )
    private Vector2f shardui$tagMouse(Matrix3x2f inverse, float mouseX, float mouseY, Vector2f destination, Operation<Vector2f> original) {
        // 仅逆变换使用与文字悬停相同的全局坐标，延迟绘制的标签提示仍使用界面坐标。
        if (!ScaleRuntime.isBackgroundLayer()) {
            GuiGraphicsMixin accessor = (GuiGraphicsMixin) (Object) this.graphics;
            mouseX = accessor.shardui$getMouseX();
            mouseY = accessor.shardui$getMouseY();
        }
        return original.call(inverse, mouseX, mouseY, destination);
    }
}
