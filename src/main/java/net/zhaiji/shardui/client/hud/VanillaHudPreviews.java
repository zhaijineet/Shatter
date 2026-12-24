package net.zhaiji.shardui.client.hud;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.zhaiji.shardui.api.client.RegisterHudEvent;
import net.zhaiji.shardui.api.client.RegisterHudEvent.PreviewContext;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static net.minecraft.resources.ResourceLocation.withDefaultNamespace;

final class VanillaHudPreviews {
    private static final List<String> PLAYERS = List.of("Steve", "Alex", "Kai", "Ari", "Noor");
    private static final Component CHAT = Component.empty()
            .append(Component.translatable("multiplayer.player.joined", "Alex").withStyle(ChatFormatting.YELLOW))
            .append("\n").append(Component.translatable("chat.type.text", "Alex", "123"));

    private VanillaHudPreviews() {}

    static void register(RegisterHudEvent event) {
        event.registerPreview(VanillaGuiLayers.CROSSHAIR, context -> {
            Minecraft minecraft = Minecraft.getInstance();
            // F3坐标轴走RenderSystem，不经过GuiGraphics的矩形测量。
            if (minecraft.options.getCameraType().isFirstPerson() && minecraft.getDebugOverlay().showDebugScreen()
                    && !context.player().isReducedDebugInfo() && !minecraft.options.reducedDebugInfo().get()) {
                return;
            }
            context.graphics().blitSprite(withDefaultNamespace("hud/crosshair"), (context.width() - 15) / 2, (context.height() - 15) / 2, 15, 15);
        });
        event.registerPreview(VanillaGuiLayers.HOTBAR, context -> {
            int center = context.width() / 2;
            context.graphics().blitSprite(withDefaultNamespace("hud/hotbar"), center - 91, context.height() - 22, 182, 22);
            context.graphics().blitSprite(withDefaultNamespace("hud/hotbar_selection"), center - 92, context.height() - 23, 24, 23);
        });
        event.registerPreview(VanillaGuiLayers.JUMP_METER, bar("hud/jump_bar"));
        event.registerPreview(VanillaGuiLayers.EXPERIENCE_BAR, bar("hud/experience_bar"));
        event.registerPreview(VanillaGuiLayers.PLAYER_HEALTH, row("hud/heart/container", "hud/heart/full"));
        event.registerPreview(VanillaGuiLayers.ARMOR_LEVEL, row("hud/armor_full"));
        event.registerPreview(VanillaGuiLayers.FOOD_LEVEL, row("hud/food_empty", "hud/food_full"));
        event.registerPreview(VanillaGuiLayers.VEHICLE_HEALTH, row("hud/heart/vehicle_container", "hud/heart/vehicle_full"));
        event.registerPreview(VanillaGuiLayers.AIR_LEVEL, row("hud/air"));
        event.registerPreview(VanillaGuiLayers.SELECTED_ITEM_NAME, label("item.minecraft.diamond_sword", false));
        event.registerPreview(VanillaGuiLayers.SPECTATOR_TOOLTIP, label("spectatorMenu.teleport", false));
        event.registerPreview(VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaHudPreviews::experienceLevel);
        event.registerPreview(VanillaGuiLayers.EFFECTS, context -> {
            context.graphics().blitSprite(withDefaultNamespace("hud/effect_background"), context.width() - 25, 1, 24, 24);
            var icon = Minecraft.getInstance().getMobEffectTextures().get(MobEffects.MOVEMENT_SPEED);
            context.graphics().blit(context.width() - 22, 4, 0, 18, 18, icon);
        });
        Consumer<PreviewContext> bossBar = bar("boss_bar/purple");
        event.registerPreview(VanillaGuiLayers.BOSS_OVERLAY, context -> {
            bossBar.accept(context);
            context.graphics().drawCenteredString(Minecraft.getInstance().font, Component.translatable("entity.minecraft.ender_dragon"), context.width() / 2, 3, -1);
        });
        event.registerPreview(VanillaGuiLayers.DEMO_OVERLAY, label("demo.remainingTime", true, "12:34"));
        event.registerPreview(VanillaGuiLayers.SCOREBOARD_SIDEBAR, VanillaHudPreviews::scoreboard);
        event.registerPreview(VanillaGuiLayers.OVERLAY_MESSAGE, label("container.isLocked", false, Component.translatable("block.minecraft.chest")));
        event.registerPreview(VanillaGuiLayers.TITLE, VanillaHudPreviews::title);
        event.registerPreview(VanillaGuiLayers.CHAT, VanillaHudPreviews::chat);
        event.registerPreview(VanillaGuiLayers.TAB_LIST, VanillaHudPreviews::playerList);
        event.registerPreview(VanillaGuiLayers.SUBTITLE_OVERLAY, VanillaHudPreviews::subtitle);
        event.registerPreview(VanillaGuiLayers.SAVING_INDICATOR, label("menu.savingLevel", true));
    }

    private static Consumer<PreviewContext> row(String... paths) {
        var sprites = Arrays.stream(paths).map(ResourceLocation::withDefaultNamespace).toList();
        return context -> {
            var bounds = context.bounds();
            if (bounds == null) {
                return;
            }
            int left = (int) Math.round(bounds.x());
            int top = (int) Math.round(bounds.y() + bounds.height()) - 9;
            for (int index = 0; index < 10; index++) {
                for (var sprite : sprites) {
                    context.graphics().blitSprite(sprite, left + index * 8, top, 9, 9);
                }
            }
        };
    }

    private static Consumer<PreviewContext> bar(String path) {
        ResourceLocation background = withDefaultNamespace(path + "_background");
        ResourceLocation progress = withDefaultNamespace(path + "_progress");
        return context -> {
            var bounds = context.bounds();
            if (bounds == null) {
                return;
            }
            int left = context.width() / 2 - 91;
            int top = (int) Math.round(bounds.y() + bounds.height()) - 5;
            context.graphics().blitSprite(background, left, top, 182, 5);
            context.graphics().blitSprite(progress, 182, 5, 0, 0, left, top, 120, 5);
        };
    }

    private static void experienceLevel(PreviewContext context) {
        GuiGraphics graphics = context.graphics();
        Font font = Minecraft.getInstance().font;
        String level = "7";
        int left = (context.width() - font.width(level)) / 2;
        int top = context.height() - 35;
        graphics.drawString(font, level, left - 1, top, 0, false);
        graphics.drawString(font, level, left + 1, top, 0, false);
        graphics.drawString(font, level, left, top - 1, 0, false);
        graphics.drawString(font, level, left, top + 1, 0, false);
        graphics.drawString(font, level, left, top, 0x80FF20, false);
    }

    private static Consumer<PreviewContext> label(String key, boolean rightAligned, Object... arguments) {
        Component text = Component.translatable(key, arguments);
        return context -> {
            var bounds = context.bounds();
            if (bounds == null) {
                return;
            }
            Font font = Minecraft.getInstance().font;
            int width = font.width(text);
            int left = (int) Math.round(bounds.x() + (bounds.width() - width) * (rightAligned ? 1 : 0.5));
            context.graphics().drawStringWithBackdrop(font, text, left, (int) Math.round(bounds.y()), width, -1);
        };
    }

    private static void scoreboard(PreviewContext context) {
        GuiGraphics graphics = context.graphics();
        Minecraft minecraft = Minecraft.getInstance();
        Component heading = Component.translatable("deathScreen.score");
        int width = Math.max(94, minecraft.font.width(heading) + 4);
        int right = context.width() - 1;
        int left = right - width;
        int top = context.height() / 2 - 40;
        graphics.fill(left, top, right, top + 9, minecraft.options.getBackgroundColor(0.4F));
        graphics.fill(left, top + 9, right, top + 55, minecraft.options.getBackgroundColor(0.3F));
        graphics.drawString(minecraft.font, heading, left + (width - minecraft.font.width(heading)) / 2, top + 1, -1, false);
        for (int index = 0; index < PLAYERS.size(); index++) {
            int line = top + 10 + index * 9;
            String score = Integer.toString(50 - 10 * index);
            graphics.drawString(minecraft.font, PLAYERS.get(index), left + 2, line, -1, false);
            graphics.drawString(minecraft.font, score, right - minecraft.font.width(score), line, 0xFF5555, false);
        }
    }

    private static void title(PreviewContext context) {
        GuiGraphics graphics = context.graphics();
        Font font = Minecraft.getInstance().font;
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(context.width() / 2, context.height() / 2, 0);
            graphics.pose().scale(4, 4, 1);
            graphics.drawCenteredString(font, Component.translatable("event.minecraft.raid"), 0, -10, -1);
            graphics.pose().scale(0.5F, 0.5F, 1);
            graphics.drawCenteredString(font, Component.translatable("event.minecraft.raid.victory"), 0, 5, -1);
        } finally {
            graphics.pose().popPose();
        }
    }

    private static void chat(PreviewContext context) {
        GuiGraphics graphics = context.graphics();
        Minecraft minecraft = Minecraft.getInstance();
        var chat = minecraft.gui.getChat();
        float scale = (float) chat.getScale();
        if (scale <= 0) {
            scale = 1;
        }
        int width = (int) Math.ceil(chat.getWidth() / scale);
        int bottom = (int) Math.floor((context.height() - 40) / scale);
        double spacing = minecraft.options.chatLineSpacing().get();
        int lineHeight = (int) (9 * (1 + spacing));
        int baseline = (int) Math.round(8 + 4 * spacing);
        var lines = minecraft.font.split(CHAT, width);
        int count = Math.min(lines.size(), chat.getLinesPerPage());
        graphics.pose().pushPose();
        try {
            graphics.pose().scale(scale, scale, 1);
            graphics.fill(0, bottom - count * lineHeight, width + 12, bottom, 0x80000000);
            for (int index = 0; index < count; index++) {
                graphics.drawString(minecraft.font, lines.get(lines.size() - 1 - index), 4, bottom - index * lineHeight - baseline, -1);
            }
        } finally {
            graphics.pose().popPose();
        }
    }

    private static void playerList(PreviewContext context) {
        GuiGraphics graphics = context.graphics();
        int left = context.width() / 2 - 65;
        graphics.fill(left, 10, left + 130, 32, 0x80000000);
        for (int index = 0; index < 2; index++) {
            int top = 12 + index * 10;
            graphics.fill(left + 1, top, left + 129, top + 8, 0x20FFFFFF);
            var skin = withDefaultNamespace(index == 0 ? "textures/entity/player/wide/steve.png" : "textures/entity/player/slim/alex.png");
            PlayerFaceRenderer.draw(graphics, skin, left + 2, top, 8, false, false);
            graphics.drawString(Minecraft.getInstance().font, PLAYERS.get(index), left + 12, top, -1);
            graphics.blitSprite(withDefaultNamespace(index == 0 ? "icon/ping_5" : "icon/ping_4"), left + 118, top, 10, 8);
        }
    }

    private static void subtitle(PreviewContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        Component text = Component.translatable("subtitles.entity.player.levelup");
        int width = Math.max(90, minecraft.font.width(text) + 24);
        int right = context.width() - 2;
        int top = context.height() - 40;
        context.graphics().fill(right - width, top, right, top + 10, minecraft.options.getBackgroundColor(0.8F));
        context.graphics().drawCenteredString(minecraft.font, text, right - width / 2, top + 1, -1);
        context.graphics().drawString(minecraft.font, ">", right - minecraft.font.width(">") - 1, top + 1, -1);
    }
}
