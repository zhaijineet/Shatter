package net.zhaiji.shardui.mixin;

import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractSliderButton.class)
public interface AbstractSliderButtonAccessor {
    @Accessor("canChangeValue")
    boolean shardui$canChangeValue();

    @Accessor("canChangeValue")
    void shardui$setCanChangeValue(boolean canChangeValue);
}
