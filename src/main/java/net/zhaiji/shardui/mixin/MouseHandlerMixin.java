package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    // 只替换鼠标换算时转为double的尺寸，不改变布局使用的整数宽高。
    @Definition(id = "getGuiScaledWidth", method = "Lcom/mojang/blaze3d/platform/Window;getGuiScaledWidth()I")
    @Expression("(double) ?.getGuiScaledWidth()")
    @ModifyExpressionValue(method = {"onPress", "onScroll", "handleAccumulatedMovement"}, at = @At("MIXINEXTRAS:EXPRESSION"), require = 4)
    private double shardui$inputWidth(double original) {
        return ScaleRuntime.inputSize(original, true);
    }

    @Definition(id = "getGuiScaledHeight", method = "Lcom/mojang/blaze3d/platform/Window;getGuiScaledHeight()I")
    @Expression("(double) ?.getGuiScaledHeight()")
    @ModifyExpressionValue(method = {"onPress", "onScroll", "handleAccumulatedMovement"}, at = @At("MIXINEXTRAS:EXPRESSION"), require = 4)
    private double shardui$inputHeight(double original) {
        return ScaleRuntime.inputSize(original, false);
    }

    @WrapMethod(method = "onPress(JIII)V")
    public void shardui$onPress(long window, int button, int action, int modifiers, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, button, action, modifiers));
    }

    @WrapMethod(method = "onScroll(JDD)V")
    public void shardui$onScroll(long window, double horizontal, double vertical, Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call(window, horizontal, vertical));
    }

    @WrapMethod(method = "handleAccumulatedMovement()V")
    public void shardui$handleAccumulatedMovement(Operation<Void> original) {
        ScaleRuntime.input(Minecraft.getInstance(), () -> original.call());
    }
}
