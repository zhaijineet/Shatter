package net.zhaiji.shatter.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public class ShatterClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue HUD_SIZE = BUILDER
            .comment("HUD size: -1 copies the GUI size once, 0 is automatic, positive numbers select a scale step")
            .defineInRange(
                    "hudSize",
                    -1,
                    -1,
                    Integer.MAX_VALUE
            );

    public static final ModConfigSpec.DoubleValue IN_GAME_SCALE = BUILDER
            .comment("Scale multiplier for the in-game HUD and overlays")
            .defineInRange(
                    "inGameScale",
                    1.0,
                    0.25,
                    4.0
            );

    public static final ModConfigSpec.ConfigValue<List<? extends String>> HUD_LAYOUT = BUILDER
            .comment("HUD layers: id|anchor|offsetX|offsetY|scale|locked|link|parent. Groups and members append their original anchor|offsetX|offsetY|scale. Hidden layers append |hidden.",
                    "Custom group names: groupName|group ID|name.")
            .defineListAllowEmpty("hudLayout", List.of(), () -> "minecraft:hotbar|NATIVE|0|0|1|false|NONE|", value -> value instanceof String);

    public static final ModConfigSpec.BooleanValue HUD_SNAP = BUILDER
            .comment("Snap to screen edges, centers and nearby HUD elements while dragging")
            .define("hudSnap", true);

    public static final ModConfigSpec.DoubleValue GUI_SCALE = BUILDER
            .comment("GUI multiplier for screens without a matching rule or with a rule set to global")
            .defineInRange(
                    "guiScale",
                    1.0,
                    0.25,
                    4.0
            );

    public static final ModConfigSpec.ConfigValue<List<? extends String>> SCREEN_SCALES = BUILDER
            .comment("Screen overrides: full.ClassName=1.25, package:full.package=0.85 or mod:example=1.0",
                    "Use full.ClassName=global or package:full.package=global to follow only the global GUI scale.",
                    "Class, nearest superclass, longest package prefix, then mod. The first valid entry for each key wins.")
            .defineListAllowEmpty(
                    "screenScales",
                    List.of(),
                    () -> "net.minecraft.client.gui.screens.inventory.InventoryScreen=1.25",
                    value -> value instanceof String
            );

    public static final ModConfigSpec.BooleanValue LOG_SCREEN_CLASS = BUILDER
            .comment("Log the runtime screen class and selected scale when a screen opens")
            .define(
                    "logScreenClass",
                    false
            );

    public static final ModConfigSpec.BooleanValue SHOW_SCALE_BUTTON = BUILDER
            .comment("Show the scale adjustment button in the top-left corner of screens")
            .define(
                    "showScaleButton",
                    false
            );

    public static final ModConfigSpec.IntValue SCALE_BUTTON_X = BUILDER
            .comment("Horizontal offset of the scale adjustment button from the top-left corner")
            .defineInRange(
                    "scaleButtonX",
                    4,
                    0,
                    10000
            );

    public static final ModConfigSpec.IntValue SCALE_BUTTON_Y = BUILDER
            .comment("Vertical offset of the scale adjustment button from the top-left corner")
            .defineInRange(
                    "scaleButtonY",
                    4,
                    0,
                    10000
            );

    public static final ModConfigSpec SPEC = BUILDER.build();
}
