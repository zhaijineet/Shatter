package net.zhaiji.shardui.mixin;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import javax.annotation.Nullable;

@Mixin(RecipeBookComponent.class)
public interface RecipeBookComponentAccessor {
    @Nullable
    @Accessor("searchBox")
    EditBox shardui$getSearchBox();
}
