package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.List;

final class HudPanelFocus extends AbstractContainerEventHandler {
    private final List<AbstractWidget> widgets;

    HudPanelFocus(List<AbstractWidget> widgets) {
        this.widgets = widgets;
    }

    @Override
    public List<AbstractWidget> children() {
        return widgets;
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
