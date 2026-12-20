package net.zhaiji.shatter.client.event;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.zhaiji.shatter.Shatter;
import net.zhaiji.shatter.client.hud.HudCapture;
import net.zhaiji.shatter.client.hud.HudProfiles;
import net.zhaiji.shatter.client.key.KeyMappings;
import net.zhaiji.shatter.client.scale.ScaleRules;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import net.zhaiji.shatter.client.screen.HudProfilesScreen;
import net.zhaiji.shatter.client.screen.ScaleAdjustmentScreen;
import net.zhaiji.shatter.config.ShatterClientConfig;

public class ClientEventHandler {
    private static volatile boolean refreshRequested = true;

    public static void handlerModConfigEvent$Loading(ModConfigEvent.Loading event) {
        reload(event);
    }

    public static void handlerModConfigEvent$Reloading(ModConfigEvent.Reloading event) {
        reload(event);
    }

    private static void reload(ModConfigEvent event) {
        if (event.getConfig().getSpec() == ShatterClientConfig.SPEC) {
            ScaleRules.reload();
            refreshRequested = true;
        }
    }

    public static void handlerClientTickEvent$Post(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        HudCapture.tick(minecraft);
        if (!ShatterClientConfig.SPEC.isLoaded()) {
            return;
        }
        if (HudProfiles.tick(minecraft, ScaleRuntime.editing(minecraft)) || refreshRequested) {
            ScaleRules.initializeHud(minecraft.options.guiScale().get());
            refresh(minecraft);
        }
    }

    public static void refresh(Minecraft minecraft) {
        refreshRequested = false;
        ScaleRuntime.refresh(minecraft);
    }

    public static void handlerRegisterKeyMappingsEvent(RegisterKeyMappingsEvent event) {
        event.register(KeyMappings.OPEN_SCALE_SCREEN);
        event.register(KeyMappings.PREVIEW);
        event.register(KeyMappings.UNDO);
        event.register(KeyMappings.REDO);
        event.register(KeyMappings.COARSE_STEP);
        event.register(KeyMappings.MOVE_UP);
        event.register(KeyMappings.MOVE_DOWN);
        event.register(KeyMappings.MOVE_LEFT);
        event.register(KeyMappings.MOVE_RIGHT);
        event.register(KeyMappings.HUD_MULTI_SELECT);
        event.register(KeyMappings.HUD_LOCK);
        event.register(KeyMappings.HUD_HIDE);
        event.register(KeyMappings.HUD_BYPASS_SNAP);
    }

    public static void handlerInputEvent$Key(InputEvent.Key event) {
        if (event.getAction() == InputConstants.PRESS) {
            toggleWithShortcut(InputConstants.getKey(event.getKey(), event.getScanCode()), event.getModifiers());
        }
    }

    public static void handlerInputEvent$MouseButton$Pre(InputEvent.MouseButton.Pre event) {
        if (event.getAction() != InputConstants.PRESS || event.getButton() < 2 && Minecraft.getInstance().screen != null) {
            return;
        }
        if (toggleWithShortcut(InputConstants.Type.MOUSE.getOrCreate(event.getButton()), event.getModifiers())) {
            event.setCanceled(true);
        }
    }

    private static boolean toggleWithShortcut(InputConstants.Key key, int modifiers) {
        if (!KeyMappings.matches(KeyMappings.OPEN_SCALE_SCREEN, key, modifiers)) {
            return false;
        }
        Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof HudProfilesScreen) {
            return false;
        }
        if (screen instanceof ScaleAdjustmentScreen editor) {
            editor.cancel();
            return true;
        }
        if (screen != null && !KeyMappings.acceptsShortcut(screen)) {
            return false;
        }
        return ScaleAdjustmentScreen.open(screen);
    }

    public static void handlerScreenEvent$Opening(ScreenEvent.Opening event) {
        Screen screen = event.getNewScreen();
        if (screen == null || !ShatterClientConfig.SPEC.isLoaded() || !ShatterClientConfig.LOG_SCREEN_CLASS.get()) {
            return;
        }
        String source = screen instanceof ScaleAdjustmentScreen || screen instanceof HudProfilesScreen ? "native" : ScaleRules.match(screen);
        Shatter.LOGGER.info("Opening {} at {}x from {}", screen.getClass().getName(),
                source.equals("native") ? 1.0 : ScaleRules.value(source), source);
    }

    public static void handlerScreenEvent$Init$Post(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (screen instanceof ScaleAdjustmentScreen || screen instanceof HudProfilesScreen || screen instanceof KeyBindsScreen
                || !ShatterClientConfig.SPEC.isLoaded() || !ShatterClientConfig.SHOW_SCALE_BUTTON.get()) {
            return;
        }
        event.addListener(new Button(Button.builder(Component.literal("S"), button -> ScaleAdjustmentScreen.open(screen))
                .width(20).tooltip(Tooltip.create(Component.translatable("shatter.scale.open_screen.tooltip")))) {
            @Override
            public int getX() {
                return Math.min(ShatterClientConfig.SCALE_BUTTON_X.get(), Math.max(0, screen.width - getWidth()));
            }

            @Override
            public int getY() {
                return Math.min(ShatterClientConfig.SCALE_BUTTON_Y.get(), Math.max(0, screen.height - getHeight()));
            }
        });
    }
}
