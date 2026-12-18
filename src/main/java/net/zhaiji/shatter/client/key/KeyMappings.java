package net.zhaiji.shatter.client.key;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

public class KeyMappings {
    public static final KeyMapping OPEN_SCALE_SCREEN = new KeyMapping(
            "key.shatter.open_scale_screen",
            KeyConflictContext.UNIVERSAL,
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_F8,
            "key.categories.shatter"
    );

    public static boolean acceptsShortcut(Screen screen) {
        if (screen instanceof KeyBindsScreen || screen instanceof BookEditScreen || screen instanceof AbstractSignEditScreen) {
            return false;
        }
        GuiEventListener focused = screen;
        while (focused instanceof ContainerEventHandler container && container.getFocused() != null) {
            focused = container.getFocused();
        }
        if (focused instanceof EditBox || focused instanceof MultiLineEditBox) {
            return false;
        }
        return screen.children().stream().noneMatch(child -> child instanceof EditBox input && input.canConsumeInput());
    }
}
