package net.zhaiji.shatter.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsMixin {
    @Accessor("guiRenderState")
    GuiRenderState shatter$getGuiRenderState();

    @Accessor("mouseX")
    int shatter$getMouseX();

    @Accessor("mouseY")
    int shatter$getMouseY();

    @Mutable
    @Accessor("pose")
    void shatter$setPose(Matrix3x2fStack pose);
}
