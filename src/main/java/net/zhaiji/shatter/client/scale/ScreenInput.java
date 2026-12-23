package net.zhaiji.shatter.client.scale;

import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.zhaiji.shatter.mixin.EditBoxAccessor;
import net.zhaiji.shatter.mixin.RecipeBookComponentAccessor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class ScreenInput {
    private ScreenInput() {}

    @Nullable
    public static GuiEventListener focused(Screen screen) {
        GuiEventListener focused = screen;
        while (focused instanceof ContainerEventHandler container && container.getFocused() != null) {
            focused = container.getFocused();
        }
        if (focused instanceof EditBox || focused instanceof MultiLineEditBox) {
            return focused;
        }
        // 创造物品栏单独管理搜索框焦点，配方书甚至不把搜索框加入控件树。
        for (GuiEventListener child : screen.children()) {
            if (child instanceof EditBox input && input.canConsumeInput()) {
                return input;
            }
        }
        EditBox search = recipeSearch(screen);
        return search != null && search.canConsumeInput() ? search : null;
    }

    @Nullable
    private static EditBox recipeSearch(Screen screen) {
        if (screen instanceof RecipeUpdateListener listener) {
            RecipeBookComponent book = listener.getRecipeBookComponent();
            if (book != null && book.isVisible()) {
                return ((RecipeBookComponentAccessor) book).shatter$getSearchBox();
            }
        }
        return null;
    }

    static void preserve(Screen screen, Runnable resize) {
        if (!(focused(screen) instanceof EditBox input) || !input.canConsumeInput()) {
            resize.run();
            return;
        }
        String value = input.getValue();
        int cursor = input.getCursorPosition();
        int anchor = ((EditBoxAccessor) input).shatter$getHighlightPos();
        List<Integer> path = new ArrayList<>();
        GuiEventListener child = screen;
        while (child instanceof ContainerEventHandler parent && parent.getFocused() != null) {
            child = parent.getFocused();
            path.add(parent.children().indexOf(child));
        }
        boolean detached = child != input;
        boolean recipe = detached && recipeSearch(screen) == input;
        if (detached) {
            path = List.of(screen.children().indexOf(input));
        }

        // 聊天和创造物品栏在Init.Post之后才回填原文，必须等整个resize结束。
        resize.run();
        List<ContainerEventHandler> parents = new ArrayList<>();
        child = recipe ? recipeSearch(screen) : screen;
        if (!recipe) {
            for (int index : path) {
                if (!(child instanceof ContainerEventHandler parent) || index < 0 || index >= parent.children().size()) {
                    return;
                }
                parents.add(parent);
                child = parent.children().get(index);
            }
        }
        if (!(child instanceof EditBox restored) || restored.getClass() != input.getClass() || !restored.isActive()
                || !restored.getMessage().equals(input.getMessage()) || !restored.getValue().equals(value)) {
            return;
        }
        if (!restored.isFocused()) {
            if (detached) {
                restored.setFocused(true);
            } else {
                ComponentPath.path(restored, parents.reversed().toArray(ContainerEventHandler[]::new)).applyFocus(true);
            }
        }
        restored.setHighlightPos(anchor);
        restored.setCursorPosition(cursor);
    }
}
