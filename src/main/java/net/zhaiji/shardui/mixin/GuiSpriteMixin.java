package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.zhaiji.shardui.client.hud.HudMeasurement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiSpriteMixin {
    @ModifyExpressionValue(
            method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;IIIII)V",
            at = {
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;getU0()F"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;getV0()F")
            }, require = 2
    )
    private float shardui$spriteStart(float original, @Local(argsOnly = true) TextureAtlasSprite sprite) {
        return original + HudMeasurement.spriteInset((GuiGraphicsExtractor) (Object) this, sprite);
    }

    @ModifyExpressionValue(
            method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;IIIII)V",
            at = {
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;getU1()F"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;getV1()F")
            }, require = 2
    )
    private float shardui$spriteEnd(float original, @Local(argsOnly = true) TextureAtlasSprite sprite) {
        return original - HudMeasurement.spriteInset((GuiGraphicsExtractor) (Object) this, sprite);
    }

    @ModifyArg(method = "enableScissor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor$ScissorStack;push(Lnet/minecraft/client/gui/navigation/ScreenRectangle;)Lnet/minecraft/client/gui/navigation/ScreenRectangle;"))
    private ScreenRectangle shardui$push(ScreenRectangle rectangle) {
        HudMeasurement.pushScissor((GuiGraphicsExtractor) (Object) this, rectangle);
        return rectangle;
    }

    @Inject(method = "disableScissor", at = @At("RETURN"))
    private void shardui$pop(CallbackInfo callback) {
        HudMeasurement.popScissor((GuiGraphicsExtractor) (Object) this);
    }
}
