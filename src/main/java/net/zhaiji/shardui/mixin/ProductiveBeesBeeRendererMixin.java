package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.zhaiji.shardui.client.scale.GuiProjection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "cy.jdkdigital.productivebees.client.render.ingredient.BeeRenderer", remap = false)
public abstract class ProductiveBeesBeeRendererMixin {
    @WrapOperation(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;IILcy/jdkdigital/productivebees/common/crafting/ingredient/BeeIngredient;Lnet/minecraft/client/Minecraft;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
            require = 0,
            remap = false
    )
    private static void shardui$render(
            EntityRenderDispatcher dispatcher, Entity entity, double entityX, double entityY, double entityZ,
            float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight,
            Operation<Void> original, @Local(argsOnly = true) GuiGraphics graphics
    ) {
        GuiProjection.directEntity(graphics, buffers, () -> original.call(dispatcher, entity, entityX, entityY, entityZ,
                yaw, partialTick, poseStack, buffers, packedLight));
    }
}
