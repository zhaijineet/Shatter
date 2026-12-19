package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.zhaiji.shatter.client.hud.HudMeasurement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsMixin {
    @Unique
    private GuiGraphics shatter$self() {
        return (GuiGraphics) (Object) this;
    }

    @Inject(method = "fill(Lnet/minecraft/client/renderer/RenderType;IIIIII)V", at = @At("HEAD"))
    private void shatter$fill(RenderType renderType, int left, int top, int right, int bottom, int depth, int color, CallbackInfo callback) {
        if ((color >>> 24) != 0) {
            HudMeasurement.rectangle(shatter$self(), left, top, right, bottom, depth);
        }
    }

    @Inject(method = "fillGradient(Lnet/minecraft/client/renderer/RenderType;IIIIIII)V", at = @At("HEAD"))
    private void shatter$gradient(RenderType renderType, int left, int top, int right, int bottom, int colorFrom, int colorTo,
                                  int depth, CallbackInfo callback) {
        if (((colorFrom | colorTo) >>> 24) != 0) {
            HudMeasurement.rectangle(shatter$self(), left, top, right, bottom, depth);
        }
    }

    @Inject(method = "fillRenderType", at = @At("HEAD"))
    private void shatter$renderType(RenderType renderType, int left, int top, int right, int bottom, int depth, CallbackInfo callback) {
        HudMeasurement.rectangle(shatter$self(), left, top, right, bottom, depth);
    }

    @ModifyExpressionValue(
            method = {
                    "blitSprite(Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;IIIII)V",
                    "blit(IIIIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;FFFF)V"
            },
            at = {
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;getU0()F"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;getV0()F")
            }, require = 4
    )
    private float shatter$spriteStart(float original, @Local(argsOnly = true) TextureAtlasSprite sprite) {
        return original + HudMeasurement.spriteInset(shatter$self(), sprite);
    }

    @ModifyExpressionValue(
            method = {
                    "blitSprite(Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;IIIII)V",
                    "blit(IIIIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;FFFF)V"
            },
            at = {
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;getU1()F"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;getV1()F")
            }, require = 4
    )
    private float shatter$spriteEnd(float original, @Local(argsOnly = true) TextureAtlasSprite sprite) {
        return original - HudMeasurement.spriteInset(shatter$self(), sprite);
    }

    @Inject(method = "innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFF)V", at = @At("HEAD"))
    private void shatter$blit(ResourceLocation texture, int left, int right, int top, int bottom, int depth,
                              float minU, float maxU, float minV, float maxV, CallbackInfo callback) {
        HudMeasurement.rectangle(shatter$self(), left, top, right, bottom, depth);
    }

    @Inject(method = "innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFFFFFF)V", at = @At("HEAD"))
    private void shatter$tintedBlit(ResourceLocation texture, int left, int right, int top, int bottom, int depth,
                                    float minU, float maxU, float minV, float maxV, float red, float green, float blue, float alpha,
                                    CallbackInfo callback) {
        if (alpha > 0) {
            HudMeasurement.rectangle(shatter$self(), left, top, right, bottom, depth);
        }
    }

    @ModifyReturnValue(
            method = {
                    "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I",
                    "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I"
            },
            at = @At("TAIL"), require = 2
    )
    private int shatter$text(int end, @Local(argsOnly = true) Font font, @Local(argsOnly = true, ordinal = 0) float left,
                              @Local(argsOnly = true, ordinal = 1) float top, @Local(argsOnly = true) boolean shadow) {
        if (end > (int) left + (shadow ? 1 : 0)) {
            HudMeasurement.rectangle(shatter$self(), left, top, end, top + font.lineHeight, 0);
        }
        return end;
    }

    @Inject(
            method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;IIII)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V")
    )
    private void shatter$item(LivingEntity entity, Level level, ItemStack stack, int left, int top, int seed, int guiOffset,
                              CallbackInfo callback) {
        HudMeasurement.rectangle(shatter$self(), left, top, left + 16, top + 16, 150);
    }

    @ModifyArg(
            method = "enableScissor",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics$ScissorStack;push(Lnet/minecraft/client/gui/navigation/ScreenRectangle;)Lnet/minecraft/client/gui/navigation/ScreenRectangle;")
    )
    private ScreenRectangle shatter$transformScissor(ScreenRectangle rectangle) {
        return HudMeasurement.transformScissor(shatter$self(), rectangle);
    }

    @Inject(method = "applyScissor", at = @At("HEAD"))
    private void shatter$scissor(ScreenRectangle rectangle, CallbackInfo callback) {
        HudMeasurement.scissor(shatter$self(), rectangle);
    }
}
