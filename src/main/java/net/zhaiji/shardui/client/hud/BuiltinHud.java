package net.zhaiji.shardui.client.hud;

import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.zhaiji.shardui.api.client.FollowMode;
import net.zhaiji.shardui.api.client.HudBounds;
import net.zhaiji.shardui.api.client.RegisterHudEvent;

public final class BuiltinHud {
    public static final Identifier EXPERIENCE_BAR = Identifier.withDefaultNamespace("experience_bar");
    public static final Identifier JUMP_METER = Identifier.withDefaultNamespace("jump_meter");
    public static final Identifier LOCATOR_BAR = Identifier.withDefaultNamespace("locator_bar");
    public static final Identifier SAVING_INDICATOR = Identifier.withDefaultNamespace("saving_indicator");
    public static final Identifier DEBUG_OVERLAY = Identifier.withDefaultNamespace("debug_overlay");

    private BuiltinHud() {}

    public static void register(RegisterHudEvent event) {
        VanillaHudPreviews.register(event);
        Identifier container = VanillaGuiLayers.CONTEXTUAL_INFO_BAR_BACKGROUND;
        event.registerContainer(container);
        event.registerElement(container, EXPERIENCE_BAR);
        event.registerElement(container, JUMP_METER);
        event.registerElement(container, LOCATOR_BAR);
        event.registerFollow(VanillaGuiLayers.CONTEXTUAL_INFO_BAR, LOCATOR_BAR, FollowMode.FULL);
        if (ModList.get().isLoaded("appleskin")) {
            event.registerInternal(appleSkin("health_offset"));
            event.registerInternal(appleSkin("food_offset"));
            registerOverlay(event, "saturation_level", VanillaGuiLayers.FOOD_LEVEL);
            registerOverlay(event, "exhaustion_level", VanillaGuiLayers.FOOD_LEVEL);
            registerOverlay(event, "hunger_restored", VanillaGuiLayers.FOOD_LEVEL);
            registerOverlay(event, "health_restored", VanillaGuiLayers.PLAYER_HEALTH);
        }
    }

    private static void registerOverlay(RegisterHudEvent event, String path, Identifier target) {
        Identifier layer = appleSkin(path);
        event.registerFollow(layer, target, FollowMode.FULL);
        event.registerFallbackBounds(layer, context -> {
            int left = context.width() / 2 + (target.equals(VanillaGuiLayers.FOOD_LEVEL) ? 10 : -91);
            return HudBounds.of(left, context.height() - 39, 81, 9);
        });
    }

    private static Identifier appleSkin(String path) {
        return Identifier.fromNamespaceAndPath("appleskin", path);
    }
}
