package net.zhaiji.shardui.client.key;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.InputQuirks;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.zhaiji.shardui.ShardUI;
import net.zhaiji.shardui.client.scale.ScreenInput;
import net.zhaiji.shardui.client.screen.HudProfilesScreen;
import net.zhaiji.shardui.client.screen.ScaleAdjustmentScreen;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.stream.IntStream;

public class KeyMappings {
    public static final KeyMapping.Category GENERAL_CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(ShardUI.MOD_ID, "general"));
    public static final KeyMapping.Category HUD_CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(ShardUI.MOD_ID, "hud"));
    public static final KeyMapping.Category PROFILE_CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(ShardUI.MOD_ID, "profiles"));
    private static final KeyModifier CONTROL = InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY ? KeyModifier.CONTROL_OR_COMMAND : KeyModifier.CONTROL;

    public static final KeyMapping OPEN_SCALE_SCREEN = new KeyMapping("key.shardui.open_scale_screen",
            KeyConflictContext.UNIVERSAL, InputConstants.Type.KEYSYM, InputConstants.KEY_F8, GENERAL_CATEGORY);
    public static final KeyMapping PREVIEW = new EditorMapping("preview", EditorContext.ALL, InputConstants.KEY_V);
    public static final KeyMapping UNDO = new EditorMapping("undo", EditorContext.ALL, CONTROL, InputConstants.KEY_Z);
    public static final KeyMapping REDO = new EditorMapping("redo", EditorContext.ALL, CONTROL, InputConstants.KEY_Y);
    public static final KeyMapping COARSE_STEP = new EditorMapping("fine_step", EditorContext.ALL, InputConstants.KEY_LSHIFT);
    public static final KeyMapping MOVE_UP = new EditorMapping("hud_move_up", EditorContext.HUD, InputConstants.KEY_UP);
    public static final KeyMapping MOVE_DOWN = new EditorMapping("hud_move_down", EditorContext.HUD, InputConstants.KEY_DOWN);
    public static final KeyMapping MOVE_LEFT = new EditorMapping("hud_move_left", EditorContext.HUD, InputConstants.KEY_LEFT);
    public static final KeyMapping MOVE_RIGHT = new EditorMapping("hud_move_right", EditorContext.HUD, InputConstants.KEY_RIGHT);
    public static final KeyMapping HUD_MULTI_SELECT = new EditorMapping("hud_multi_select", EditorContext.HUD, InputConstants.KEY_LSHIFT);
    public static final KeyMapping HUD_HIDE = new EditorMapping("hud_hide", EditorContext.HUD, InputConstants.KEY_H);
    public static final KeyMapping HUD_RENAME = new EditorMapping("hud_rename", EditorContext.HUD, InputConstants.UNKNOWN.getValue());
    public static final KeyMapping HUD_LOCK = new EditorMapping("hud_lock", EditorContext.HUD, InputConstants.KEY_LALT);
    public static final KeyMapping HUD_BYPASS_SNAP = new EditorMapping("hud_bypass_snap", EditorContext.HUD, InputConstants.KEY_LCONTROL);
    public static final KeyMapping PROFILE_PREVIOUS = profileKey("previous");
    public static final KeyMapping PROFILE_NEXT = profileKey("next");
    public static final List<KeyMapping> PROFILE_SLOTS = IntStream.range(0, 10)
            .mapToObj(slot -> profileKey("slot_" + slot)).toList();

    private static KeyMapping profileKey(String action) {
        return new KeyMapping("key.shardui.profile_" + action, KeyConflictContext.IN_GAME,
                InputConstants.UNKNOWN, PROFILE_CATEGORY);
    }

    private enum EditorContext implements IKeyConflictContext {
        ALL, HUD;

        @Override
        public boolean isActive() {
            return Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen screen && (this == ALL || screen.editingLayout());
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other instanceof EditorContext || other == KeyConflictContext.GUI || other == KeyConflictContext.UNIVERSAL;
        }
    }

    private static final class EditorMapping extends KeyMapping {
        private EditorMapping(String action, EditorContext context, int key) {
            this(action, context, KeyModifier.NONE, key);
        }

        private EditorMapping(String action, EditorContext context, KeyModifier modifier, int key) {
            super("key.shardui." + action, context, modifier, InputConstants.Type.KEYSYM, key,
                    context == EditorContext.HUD ? HUD_CATEGORY : GENERAL_CATEGORY);
        }

        @Override
        public void setKey(InputConstants.Key key) {
            // 原版控制界面的鼠标改绑只调用setKey，不会清除之前的组合键。
            if (key.getType() == InputConstants.Type.MOUSE && !key.equals(getKey())) {
                setKeyModifierAndCode(KeyModifier.NONE, key);
            } else {
                super.setKey(key);
            }
        }

        private boolean sharedDefaults(KeyMapping other) {
            // 默认Shift同时用于粗调和多选，Ctrl同时用于关闭吸附和撤销/重做。
            return other instanceof EditorMapping && other != this && isDefault() && other.isDefault();
        }

        @Override
        public boolean same(KeyMapping other) {
            return other.getKeyConflictContext() != KeyConflictContext.IN_GAME && !sharedDefaults(other) && super.same(other);
        }

        @Override
        public boolean hasKeyModifierConflict(KeyMapping other) {
            return !sharedDefaults(other) && super.hasKeyModifierConflict(other);
        }
    }

    public static boolean matches(KeyMapping mapping, InputConstants.Key key) {
        return matches(mapping, key, 0);
    }

    public static boolean matches(KeyMapping mapping, InputConstants.Key key, int modifiers) {
        if (mapping.isUnbound() || !mapping.getKeyConflictContext().isActive() || key.equals(InputConstants.UNKNOWN)) {
            return false;
        }
        if ((mapping == UNDO || mapping == REDO) && key.equals(UNDO.getDefaultKey())
                && active(CONTROL, modifiers) && active(KeyModifier.SHIFT, modifiers)) {
            return mapping == REDO && REDO.isDefault();
        }
        if (!mapping.getKey().equals(key) && !rightKey(mapping).equals(key)) {
            return false;
        }
        KeyModifier modifier = mapping.getKeyModifier();
        if (modifier != KeyModifier.NONE) {
            return active(modifier, modifiers);
        }
        if (mapping.getKeyConflictContext() == EditorContext.ALL && mapping != COARSE_STEP
                || mapping.getKeyConflictContext() == KeyConflictContext.IN_GAME) {
            for (KeyModifier candidate : KeyModifier.MODIFIER_VALUES) {
                if (!candidate.matches(key) && active(candidate, modifiers)) {
                    return false;
                }
            }
        }
        return true;
    }

    static InputConstants.Key rightKey(KeyMapping mapping) {
        if (!mapping.isDefault()) {
            return InputConstants.UNKNOWN;
        }
        return switch (mapping.getKey().getValue()) {
            case InputConstants.KEY_LSHIFT -> InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_RSHIFT);
            case InputConstants.KEY_LALT -> InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_RALT);
            case InputConstants.KEY_LCONTROL -> InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_RCONTROL);
            default -> InputConstants.UNKNOWN;
        };
    }

    static boolean active(KeyModifier modifier, int modifiers) {
        int mask = switch (modifier) {
            case SHIFT -> GLFW.GLFW_MOD_SHIFT;
            case CONTROL -> GLFW.GLFW_MOD_CONTROL;
            case CONTROL_OR_COMMAND -> InputQuirks.EDIT_SHORTCUT_KEY_MODIFIER;
            case ALT -> GLFW.GLFW_MOD_ALT;
            case NONE -> 0;
        };
        return (modifiers & mask) != 0 || modifier.isActive(null);
    }

    private static boolean protectedScreen(Screen screen) {
        return screen instanceof KeyBindsScreen || screen instanceof BookEditScreen || screen instanceof AbstractSignEditScreen
                || screen instanceof ScaleAdjustmentScreen || screen instanceof HudProfilesScreen;
    }

    private static boolean functionKey(int keyCode) {
        return keyCode >= GLFW.GLFW_KEY_F1 && keyCode <= GLFW.GLFW_KEY_F25;
    }

    public static boolean matchesInputShortcut(Screen screen, int keyCode, int modifiers) {
        return functionKey(keyCode) && !protectedScreen(screen)
                && matches(OPEN_SCALE_SCREEN, InputConstants.Type.KEYSYM.getOrCreate(keyCode), modifiers)
                && ScreenInput.focused(screen) instanceof EditBox input && input.canConsumeInput();
    }

    public static boolean acceptsShortcut(Screen screen, InputConstants.Key key) {
        if (protectedScreen(screen)) {
            return false;
        }
        GuiEventListener focused = ScreenInput.focused(screen);
        return focused == null || focused instanceof EditBox input && input.canConsumeInput()
                && key.getType() == InputConstants.Type.KEYSYM && functionKey(key.getValue());
    }
}
