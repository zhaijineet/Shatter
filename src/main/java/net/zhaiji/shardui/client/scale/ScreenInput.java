package net.zhaiji.shardui.client.scale;

import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.client.gui.screens.inventory.CommandBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.MinecartCommandBlockEditScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.zhaiji.shardui.mixin.AbstractCommandBlockEditScreenAccessor;
import net.zhaiji.shardui.mixin.ChatScreenAccessor;
import net.zhaiji.shardui.mixin.CommandSuggestionsAccessor;
import net.zhaiji.shardui.mixin.EditBoxAccessor;
import net.zhaiji.shardui.mixin.RecipeBookComponentAccessor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class ScreenInput {
    private static final CallScope<ShareToLanScreen> LAN_RESIZE = new CallScope<>();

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
                return ((RecipeBookComponentAccessor) book).shardui$getSearchBox();
            }
        }
        return null;
    }

    public static boolean preservingLanSettings(ShareToLanScreen screen) {
        return LAN_RESIZE.current() == screen;
    }

    static void preserve(Screen screen, Runnable resize) {
        if (screen.getClass() == ShareToLanScreen.class) {
            preserveSelection(screen, () -> LAN_RESIZE.run((ShareToLanScreen) screen, resize));
        } else if (screen.getClass() == ChatScreen.class || screen.getClass() == InBedChatScreen.class) {
            preserveChat(screen, resize);
        } else {
            preserveSelection(screen, resize);
        }
    }

    private static void preserveChat(Screen screen, Runnable resize) {
        ChatScreenAccessor chat = (ChatScreenAccessor) screen;
        int historyPosition = chat.shardui$getHistoryPosition();
        var previous = chat.shardui$getCommandSuggestions();
        preserveSelection(screen, resize);
        var suggestions = chat.shardui$getCommandSuggestions();
        if (previous == null || suggestions == null || previous == suggestions) {
            return;
        }
        // 原版只重置历史索引，直接复位才能保留historyBuffer中的草稿，不触发翻历史时的覆盖。
        chat.shardui$setHistoryPosition(Math.min(historyPosition, chat.shardui$getHistoryPosition()));
        suggestions.setAllowSuggestions(((CommandSuggestionsAccessor) previous).shardui$getAllowSuggestions());
        suggestions.updateCommandInfo();
    }

    private static void preserveSelection(Screen screen, Runnable resize) {
        if (!(focused(screen) instanceof EditBox input) || !input.canConsumeInput()) {
            resize.run();
            return;
        }
        String value = input.getValue();
        int cursor = input.getCursorPosition();
        int anchor = ((EditBoxAccessor) input).shardui$getHighlightPos();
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
        if (restored.getCursorPosition() != cursor
                && (screen.getClass() == CommandBlockEditScreen.class || screen.getClass() == MinecartCommandBlockEditScreen.class)
                && ((AbstractCommandBlockEditScreenAccessor) screen).shardui$getCommandEdit() == restored) {
            // 命令框的原版响应器会按光标位置更新建议，保留已恢复的选区锚点。
            restored.moveCursorTo(cursor, true);
        } else {
            restored.setCursorPosition(cursor);
        }
    }
}
