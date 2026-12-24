package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.ClientHooks;
import net.zhaiji.shardui.client.scale.GuiMetrics;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientHooks.class)
public abstract class ClientHooksMixin {
    @WrapOperation(
            method = "lambda$resizeGuiLayers$0",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;resize(II)V")
    )
    private static void shardui$resizeLayer(Screen screen, int width, int height, Operation<Void> original) {
        Minecraft minecraft = Minecraft.getInstance();
        GuiMetrics metrics = ScaleRuntime.screen(minecraft, screen);
        ScaleRuntime.resizeLayer(minecraft, screen, metrics, () -> original.call(screen, metrics.width(), metrics.height()));
    }

    @WrapMethod(method = "popGuiLayer(Lnet/minecraft/client/Minecraft;)V")
    private static void shardui$popGuiLayer(Minecraft minecraft, Operation<Void> original) {
        Screen previous = minecraft.screen;
        original.call(minecraft);
        ScaleRuntime.restoreParent(minecraft, previous);
    }

    @Definition(id = "getGuiScaledWidth", method = "Lcom/mojang/blaze3d/platform/Window;getGuiScaledWidth()I")
    @Expression("(double) ?.getGuiScaledWidth()")
    @ModifyExpressionValue(method = {"onScreenMouseScrollPre", "onScreenMouseScrollPost"}, at = @At("MIXINEXTRAS:EXPRESSION"), require = 2)
    private static double shardui$scrollWidth(double original) {
        return ScaleRuntime.inputSize(original, true);
    }

    @Definition(id = "getGuiScaledHeight", method = "Lcom/mojang/blaze3d/platform/Window;getGuiScaledHeight()I")
    @Expression("(double) ?.getGuiScaledHeight()")
    @ModifyExpressionValue(method = {"onScreenMouseScrollPre", "onScreenMouseScrollPost"}, at = @At("MIXINEXTRAS:EXPRESSION"), require = 2)
    private static double shardui$scrollHeight(double original) {
        return ScaleRuntime.inputSize(original, false);
    }

    @WrapMethod(method = "drawScreenInternal(Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V")
    private static void shardui$drawScreenInternal(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, Operation<Void> original) {
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        GuiMetrics metrics = ScaleRuntime.screen(minecraft, screen);
        boolean scaled = metrics.scale() != ScaleRuntime.nativeScale(window);
        int cursorX = scaled ? GuiMetrics.cursor(mouseX, minecraft.mouseHandler.xpos(), metrics.projectionWidth(), window.getScreenWidth()) : mouseX;
        int cursorY = scaled ? GuiMetrics.cursor(mouseY, minecraft.mouseHandler.ypos(), metrics.projectionHeight(), window.getScreenHeight()) : mouseY;
        boolean backgroundLayer = mouseX == Integer.MAX_VALUE && mouseY == Integer.MAX_VALUE && screen != minecraft.screen;
        // 后台使用同一渲染队列，但不共享提取器缓存的鼠标、光标、输入法和延迟提示。
        GuiGraphicsExtractor layer = backgroundLayer
                ? new GuiGraphicsExtractor(minecraft, ((GuiGraphicsMixin) graphics).shardui$getGuiRenderState(), cursorX, cursorY)
                : graphics;
        ScaleRuntime.draw(layer, metrics, backgroundLayer, () -> original.call(screen, layer, cursorX, cursorY, partialTick));
    }
}
