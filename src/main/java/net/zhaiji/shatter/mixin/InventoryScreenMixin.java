package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.zhaiji.shatter.client.scale.GuiProjection;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;

import javax.annotation.Nullable;

@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
    @WrapMethod(method = "renderEntityInInventory(Lnet/minecraft/client/gui/GuiGraphics;FFFLorg/joml/Vector3f;Lorg/joml/Quaternionf;Lorg/joml/Quaternionf;Lnet/minecraft/world/entity/LivingEntity;)V")
    private static void shatter$renderEntityInInventory(
            GuiGraphics graphics, float centerX, float centerY, float scale, Vector3f translation,
            Quaternionf rotation, @Nullable Quaternionf camera, LivingEntity entity, Operation<Void> original
    ) {
        GuiProjection.entity(graphics, () -> original.call(graphics, centerX, centerY, scale, translation, rotation, camera, entity));
    }
}
