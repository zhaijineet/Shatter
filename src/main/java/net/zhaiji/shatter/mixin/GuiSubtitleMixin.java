package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.zhaiji.shatter.client.hud.HudLayers;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Gui.class)
public abstract class GuiSubtitleMixin {
    @WrapOperation(
            method = "extractSubtitleOverlay",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Gui;deferredSubtitles:Ljava/lang/Runnable;", opcode = Opcodes.PUTFIELD)
    )
    private void shatter$defer(Gui gui, Runnable subtitles, Operation<Void> original, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
        GuiMetrics metrics = ScaleRuntime.current(Minecraft.getInstance().getWindow());
        if (subtitles == null || metrics == null) {
            original.call(gui, subtitles);
            return;
        }
        // 字幕可能在界面背景或帧末才提取，此时原来的HUD作用域已结束。
        Runnable subtitle = HudLayers.deferSubtitle(graphics, subtitles);
        Runnable deferred = () -> ScaleRuntime.draw(graphics, metrics, subtitle);
        original.call(gui, deferred);
    }
}
