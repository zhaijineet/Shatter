package net.zhaiji.shatter.client.hud;

import net.minecraft.client.Minecraft;

import java.util.Map;

final class VanillaHudBounds {
    private VanillaHudBounds() {}

    static void seed(Map<String, HudBox> bounds, int width, int height) {
        int center = width / 2;
        int middle = height / 2;
        HudBox meter = new HudBox(center - 91, height - 29, center + 91, height - 24);
        HudBox food = new HudBox(center + 10, height - 39, center + 91, height - 30);
        int crosshairLeft = (width - 15) / 2;
        int crosshairTop = (height - 15) / 2;
        bounds.put("minecraft:crosshair", new HudBox(crosshairLeft, crosshairTop, crosshairLeft + 15, crosshairTop + 15));
        var chat = Minecraft.getInstance().gui.getChat();
        double chatScale = chat.getScale() > 0 ? chat.getScale() : 1;
        double chatWidth = (Math.ceil(chat.getWidth() / chatScale) + 12) * chatScale;
        double chatBottom = Math.floor((height - 40) / chatScale) * chatScale;
        bounds.put("minecraft:chat", new HudBox(0, chatBottom - chat.getHeight() * chatScale, chatWidth, chatBottom));
        bounds.put("minecraft:hotbar", hotbar(center, height));
        bounds.put("minecraft:jump_meter", meter);
        bounds.put("minecraft:experience_bar", meter);
        bounds.put("minecraft:player_health", new HudBox(center - 91, height - 39, center - 10, height - 30));
        bounds.put("minecraft:armor_level", new HudBox(center - 91, height - 49, center - 10, height - 40));
        bounds.put("minecraft:food_level", food);
        bounds.put("minecraft:vehicle_health", food);
        bounds.put("minecraft:air_level", new HudBox(center + 10, height - 49, center + 91, height - 40));
        bounds.put("minecraft:selected_item_name", new HudBox(center - 40, height - 59, center + 40, height - 50));
        bounds.put("minecraft:spectator_tooltip", new HudBox(center - 40, height - 35, center + 40, height - 26));
        bounds.put("minecraft:experience_level", new HudBox(center - 5, height - 36, center + 5, height - 25));
        bounds.put("minecraft:effects", new HudBox(width - 25, 1, width - 1, 25));
        bounds.put("minecraft:boss_overlay", new HudBox(center - 91, 3, center + 91, 17));
        bounds.put("minecraft:demo_overlay", new HudBox(width - 110, 5, width - 10, 14));
        bounds.put("minecraft:scoreboard_sidebar", new HudBox(width - 95, middle - 40, width - 1, middle + 15));
        bounds.put("minecraft:overlay_message", new HudBox(center - 40, height - 72, center + 40, height - 63));
        bounds.put("minecraft:title", new HudBox(center - 60, middle - 40, center + 60, middle + 28));
        bounds.put("minecraft:tab_list", new HudBox(center - 65, 10, center + 65, 32));
        bounds.put("minecraft:subtitle_overlay", new HudBox(width - 92, height - 40, width - 2, height - 30));
        bounds.put("minecraft:saving_indicator", new HudBox(width - 62, height - 35, width - 2, height - 26));
    }

    private static HudBox hotbar(int center, int height) {
        return new HudBox(center - 92, height - 23, center + 92, height);
    }

    static HudBox stabilize(String id, HudBox measured, int width, int height) {
        int center = width / 2;
        // 快捷栏的选择框、副手和状态条的抖动、剩余气泡数不应改变缩放支点。
        return switch (id) {
            case "minecraft:crosshair" -> {
                int left = (width - 15) / 2;
                int top = (height - 15) / 2;
                yield measured.left() >= left - 1 && measured.top() == top && measured.right() <= left + 17 && measured.bottom() >= top + 15
                        ? new HudBox(left, top, left + 15, top + 15) : measured;
            }
            case "minecraft:hotbar" -> measured.left() <= center - 91 && measured.right() >= center + 91 && measured.bottom() >= height
                    ? hotbar(center, height) : measured;
            case "minecraft:food_level" -> {
                int top = height - Minecraft.getInstance().gui.rightHeight + 10;
                yield Math.abs(measured.top() - top) <= 1 && Math.abs(measured.bottom() - top - 9) <= 1
                        ? new HudBox(measured.left(), top, measured.right(), top + 9) : measured;
            }
            case "minecraft:player_health" -> {
                int top = height - Minecraft.getInstance().gui.leftHeight + 10;
                double bottom = Math.abs(measured.bottom() - height + 30) <= 2 ? height - 30 : measured.bottom();
                yield Math.abs(measured.top() - top) <= 2 ? new HudBox(measured.left(), top, measured.right(), bottom) : measured;
            }
            case "minecraft:air_level" -> new HudBox(measured.right() - 81, measured.top(), measured.right(), measured.bottom());
            default -> measured;
        };
    }
}
