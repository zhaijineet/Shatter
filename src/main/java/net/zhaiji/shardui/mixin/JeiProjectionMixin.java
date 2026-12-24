package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "mezz.jei.neoforge.startup.EventRegistration", remap = false)
public abstract class JeiProjectionMixin {
    @ModifyExpressionValue(
            method = "runWithIdentityPose",
            at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;identity()Lorg/joml/Matrix3x2f;"),
            require = 0
    )
    private static Matrix3x2f shardui$screenOrigin(Matrix3x2f pose) {
        // JEI清除容器的局部平移时，保留界面需要的基础倍率。
        float scale = ScaleRuntime.projectionScale();
        return scale == 1.0F ? pose : pose.scale(scale, scale);
    }
}
