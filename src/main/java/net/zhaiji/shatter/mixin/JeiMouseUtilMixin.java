package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"mezz.jei.gui.input.MouseUtil", "mezz.jei.common.input.MouseUtil"}, remap = false)
public abstract class JeiMouseUtilMixin {
    @ModifyReturnValue(
            method = "getX()D",
            at = @At("RETURN"),
            require = 0
    )
    private static double shatter$getX(double original) {
        return shatter$pointer(original, true);
    }

    @ModifyReturnValue(
            method = "getY()D",
            at = @At("RETURN"),
            require = 0
    )
    private static double shatter$getY(double original) {
        return shatter$pointer(original, false);
    }

    @Unique
    private static double shatter$pointer(double original, boolean horizontal) {
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        if (minecraft.screen == null || minecraft.getOverlay() != null) {
            return original;
        }
        GuiMetrics metrics = ScaleRuntime.current(window);
        if (metrics == null) {
            metrics = ScaleRuntime.screen(minecraft, minecraft.screen);
        }
        if (metrics.scale() == ScaleRuntime.nativeScale(window)) {
            return original;
        }
        int size = horizontal ? window.getScreenWidth() : window.getScreenHeight();
        double position = horizontal ? minecraft.mouseHandler.xpos() : minecraft.mouseHandler.ypos();
        double target = horizontal ? metrics.projectionWidth() : metrics.projectionHeight();
        return size <= 0 ? original : position * target / size;
    }
}
