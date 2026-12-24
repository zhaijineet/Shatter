package net.zhaiji.shardui.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsMixin {
    @Accessor("guiRenderState")
    GuiRenderState shardui$getGuiRenderState();

    @Accessor("mouseX")
    int shardui$getMouseX();

    @Accessor("mouseY")
    int shardui$getMouseY();

    @Mutable
    @Accessor("pose")
    void shardui$setPose(Matrix3x2fStack pose);
}
