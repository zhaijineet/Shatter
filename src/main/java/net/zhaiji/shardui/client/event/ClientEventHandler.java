package net.zhaiji.shardui.client.event;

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
import net.zhaiji.shardui.ShardUI;
import net.zhaiji.shardui.client.hud.HudCapture;
import net.zhaiji.shardui.client.hud.HudProfiles;
import net.zhaiji.shardui.client.hud.HudTransition;
import net.zhaiji.shardui.client.key.KeyMappings;
import net.zhaiji.shardui.client.scale.ScaleRules;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import net.zhaiji.shardui.client.screen.HudProfilesScreen;
import net.zhaiji.shardui.client.screen.ScaleAdjustmentScreen;
import net.zhaiji.shardui.config.ShardUIClientConfig;
import net.zhaiji.shardui.mixin.GuiAccessor;
import org.jspecify.annotations.Nullable;

public class ClientEventHandler {
    private static volatile boolean refreshRequested = true;
    @Nullable
    private static Component profileMessage;

    public static void handlerModConfigEvent$Loading(ModConfigEvent.Loading event) {
        reload(event);
    }

    public static void handlerModConfigEvent$Reloading(ModConfigEvent.Reloading event) {
        reload(event);
    }

    private static void reload(ModConfigEvent event) {
        if (event.getConfig().getSpec() == ShardUIClientConfig.SPEC) {
            ScaleRules.reload();
            refreshRequested = true;
        }
    }

    public static void handlerClientTickEvent$Post(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        HudCapture.tick(minecraft);
        if (!ShardUIClientConfig.SPEC.isLoaded()) {
            return;
        }
        var previous = HudProfiles.current();
        boolean switched = HudProfiles.tick(minecraft, ScaleRuntime.editing(minecraft));
        if (switched || refreshRequested) {
            boolean animate = switched && !refreshRequested;
            ScaleRules.initializeHud(minecraft.options.guiScale().get());
            refresh(minecraft);
            if (animate) {
                HudTransition.switched(previous);
            }
        }
    }

    public static void refresh(Minecraft minecraft) {
        refreshRequested = false;
        ScaleRuntime.refresh(minecraft);
    }

    public static void handlerRegisterKeyMappingsEvent(RegisterKeyMappingsEvent event) {
        event.registerCategory(KeyMappings.GENERAL_CATEGORY);
        event.registerCategory(KeyMappings.HUD_CATEGORY);
        event.registerCategory(KeyMappings.PROFILE_CATEGORY);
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
        event.register(KeyMappings.HUD_RENAME);
        event.register(KeyMappings.HUD_LOCK);
        event.register(KeyMappings.HUD_HIDE);
        event.register(KeyMappings.HUD_BYPASS_SNAP);
        event.register(KeyMappings.PROFILE_PREVIOUS);
        event.register(KeyMappings.PROFILE_NEXT);
        KeyMappings.PROFILE_SLOTS.forEach(event::register);
    }

    public static void handlerInputEvent$Key(InputEvent.Key event) {
        if (event.getAction() == InputConstants.PRESS) {
            toggleWithShortcut(InputConstants.getKey(event.getKeyEvent()), event.getModifiers());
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

    public static boolean openFromInput(Screen screen, int keyCode, int modifiers) {
        return KeyMappings.matchesInputShortcut(screen, keyCode, modifiers) && ScaleAdjustmentScreen.open(screen);
    }

    private static boolean toggleWithShortcut(InputConstants.Key key, int modifiers) {
        if (!KeyMappings.matches(KeyMappings.OPEN_SCALE_SCREEN, key, modifiers)) {
            return switchProfile(key, modifiers);
        }
        Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof HudProfilesScreen) {
            return false;
        }
        if (screen instanceof ScaleAdjustmentScreen editor) {
            editor.cancel();
            return true;
        }
        if (screen != null && !KeyMappings.acceptsShortcut(screen, key)) {
            return false;
        }
        return ScaleAdjustmentScreen.open(screen);
    }

    private static boolean switchProfile(InputConstants.Key key, int modifiers) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.getOverlay() != null || minecraft.player == null || minecraft.level == null
                || !minecraft.isWindowActive() || !HudProfiles.writable() || !ShardUIClientConfig.SPEC.isLoaded()) {
            return false;
        }
        String target;
        if (KeyMappings.matches(KeyMappings.PROFILE_PREVIOUS, key, modifiers)) {
            target = HudProfiles.adjacentId(-1);
        } else if (KeyMappings.matches(KeyMappings.PROFILE_NEXT, key, modifiers)) {
            target = HudProfiles.adjacentId(1);
        } else {
            int slot = 0;
            while (slot < KeyMappings.PROFILE_SLOTS.size() && !KeyMappings.matches(KeyMappings.PROFILE_SLOTS.get(slot), key, modifiers)) {
                slot++;
            }
            if (slot == KeyMappings.PROFILE_SLOTS.size()) {
                return false;
            }
            target = HudProfiles.slotId(slot);
            if (target == null) {
                minecraft.player.sendOverlayMessage(Component.translatable("shardui.scale.empty_slot", slot));
                return true;
            }
        }
        if (HudProfiles.automatic()) {
            minecraft.player.sendOverlayMessage(Component.translatable("shardui.profiles.manual_required"));
            return true;
        }
        if (!HudProfiles.wouldChangeSelection(target)) {
            return true;
        }
        try {
            var previous = HudProfiles.current();
            HudProfiles.use(target);
            HudTransition.switched(previous);
            Component name = HudProfilesScreen.name(HudProfiles.current());
            profileMessage = Component.translatable("shardui.scale.hud_profile", name);
            minecraft.player.sendOverlayMessage(profileMessage);
        } catch (IllegalArgumentException | IllegalStateException failure) {
            minecraft.player.sendOverlayMessage(Component.translatable("shardui.scale.switch_failed"));
        }
        return true;
    }

    public static void clearProfileMessage() {
        if (profileMessage == null) {
            return;
        }
        GuiAccessor gui = (GuiAccessor) Minecraft.getInstance().gui;
        if (gui.shardui$getOverlayMessage() == profileMessage) {
            gui.shardui$setOverlayMessageTime(0);
        }
        profileMessage = null;
    }

    public static void handlerScreenEvent$Opening(ScreenEvent.Opening event) {
        Screen screen = event.getNewScreen();
        if (screen == null || !ShardUIClientConfig.SPEC.isLoaded() || !ShardUIClientConfig.LOG_SCREEN_CLASS.get()) {
            return;
        }
        String source = screen instanceof ScaleAdjustmentScreen || screen instanceof HudProfilesScreen ? "native" : ScaleRules.match(screen);
        ShardUI.LOGGER.info("Opening {} at {}x from {}", screen.getClass().getName(),
                source.equals("native") ? 1.0 : ScaleRules.value(source), source);
    }

    public static void handlerScreenEvent$Init$Post(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (screen instanceof ScaleAdjustmentScreen || screen instanceof HudProfilesScreen || screen instanceof KeyBindsScreen
                || !ShardUIClientConfig.SPEC.isLoaded() || !ShardUIClientConfig.SHOW_SCALE_BUTTON.get()) {
            return;
        }
        event.addListener(new Button.Plain(Button.builder(Component.literal("S"), button -> ScaleAdjustmentScreen.open(screen))
                .width(20).tooltip(Tooltip.create(Component.translatable("shardui.scale.open_screen.tooltip")))) {
            @Override
            public int getX() {
                return Math.min(ShardUIClientConfig.SCALE_BUTTON_X.get(), Math.max(0, screen.width - getWidth()));
            }

            @Override
            public int getY() {
                return Math.min(ShardUIClientConfig.SCALE_BUTTON_Y.get(), Math.max(0, screen.height - getHeight()));
            }
        });
    }
}
