package net.zhaiji.shatter.mixin;

import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractSliderButton.class)
public interface AbstractSliderButtonAccessor {
    @Accessor("canChangeValue")
    boolean shatter$canChangeValue();

    @Accessor("canChangeValue")
    void shatter$setCanChangeValue(boolean canChangeValue);
}
