package net.zhaiji.shatter.client.hud;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.zhaiji.shatter.api.client.FollowMode;
import net.zhaiji.shatter.api.client.HudBounds;
import net.zhaiji.shatter.api.client.RegisterHudEvent;

public final class BuiltinHud {
    private BuiltinHud() {}

    public static void register(RegisterHudEvent event) {
        VanillaHudPreviews.register(event);
        if (ModList.get().isLoaded("appleskin")) {
            event.registerInternal(appleSkin("health_offset"));
            event.registerInternal(appleSkin("food_offset"));
            registerOverlay(event, "saturation_level", VanillaGuiLayers.FOOD_LEVEL);
            registerOverlay(event, "exhaustion_level", VanillaGuiLayers.FOOD_LEVEL);
            registerOverlay(event, "hunger_restored", VanillaGuiLayers.FOOD_LEVEL);
            registerOverlay(event, "health_restored", VanillaGuiLayers.PLAYER_HEALTH);
        }
    }

    private static void registerOverlay(RegisterHudEvent event, String path, ResourceLocation target) {
        ResourceLocation layer = appleSkin(path);
        event.registerFollow(layer, target, FollowMode.FULL);
        event.registerFallbackBounds(layer, context -> {
            int left = context.width() / 2 + (target.equals(VanillaGuiLayers.FOOD_LEVEL) ? 10 : -91);
            return HudBounds.of(left, context.height() - 39, 81, 9);
        });
    }

    private static ResourceLocation appleSkin(String path) {
        return ResourceLocation.fromNamespaceAndPath("appleskin", path);
    }
}
