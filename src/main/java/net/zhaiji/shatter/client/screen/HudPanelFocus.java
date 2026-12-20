package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

final class HudPanelFocus extends AbstractContainerEventHandler implements NarratableEntry {
    private final HudPanel panel;
    private NarratableEntry lastNarratable;

    HudPanelFocus(HudPanel panel) {
        this.panel = panel;
    }

    @Override
    public List<AbstractWidget> children() {
        return panel.activeWidgets();
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return getChildAt(mouseX, mouseY).isPresent();
    }

    @Override
    public GuiEventListener getFocused() {
        GuiEventListener focused = super.getFocused();
        return focused != null && children().contains(focused) ? focused : null;
    }

    @Override
    public boolean isActive() {
        return !children().isEmpty();
    }

    @Override
    public NarrationPriority narrationPriority() {
        Screen.NarratableSearchResult result = Screen.findNarratableWidget(children(), lastNarratable);
        return result == null ? NarrationPriority.NONE : result.priority;
    }

    @Override
    public void updateNarration(NarrationElementOutput output) {
        List<AbstractWidget> widgets = children();
        Screen.NarratableSearchResult result = Screen.findNarratableWidget(widgets, lastNarratable);
        if (result == null) {
            return;
        }
        if (result.priority.isTerminal()) {
            lastNarratable = result.entry;
        }
        if (widgets.size() > 1) {
            output.add(NarratedElementType.POSITION, Component.translatable("narrator.position.screen", result.index + 1, widgets.size()));
        }
        result.entry.updateNarration(output.nest());
    }

    @Override
    public void setFocused(GuiEventListener listener) {
        super.setFocused(listener);
        if (listener instanceof ScaleSliderButton slider) {
            slider.startEditing();
        }
    }

    boolean navigate(int keyCode, int modifiers, boolean hasCanvas) {
        ComponentPath path;
        if (keyCode == InputConstants.KEY_TAB) {
            boolean backward = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 || Screen.hasShiftDown();
            var navigation = new FocusNavigationEvent.TabNavigation(!backward);
            path = nextFocusPath(navigation);
            if (path == null) {
                setFocused(null);
                if (!hasCanvas) {
                    path = nextFocusPath(navigation);
                }
            }
        } else {
            ScreenDirection direction = switch (keyCode) {
                case InputConstants.KEY_UP -> ScreenDirection.UP;
                case InputConstants.KEY_DOWN -> ScreenDirection.DOWN;
                case InputConstants.KEY_LEFT -> ScreenDirection.LEFT;
                case InputConstants.KEY_RIGHT -> ScreenDirection.RIGHT;
                default -> null;
            };
            if (direction == null || getFocused() == null) {
                return false;
            }
            path = nextFocusPath(new FocusNavigationEvent.ArrowNavigation(direction));
        }
        if (path != null) {
            path.applyFocus(true);
        }
        return true;
    }
}
