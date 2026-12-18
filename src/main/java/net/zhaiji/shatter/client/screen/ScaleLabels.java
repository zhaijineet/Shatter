package net.zhaiji.shatter.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.zhaiji.shatter.client.scale.ScaleDraft;
import net.zhaiji.shatter.client.scale.ScaleDraft.Mode;

final class ScaleLabels {
    private static final int TOOLTIP_WIDTH = 170;

    private ScaleLabels() {}

    static Component text(String name, Object... arguments) {
        return Component.translatable("shatter.scale." + name, arguments);
    }

    static int percent(ScaleDraft draft, String key) {
        return (int) Math.round(draft.value(key) * 100);
    }

    static boolean global(String key) {
        return key.equals("gui") || key.equals("hud");
    }

    static String scope(ScaleDraft draft, String key) {
        if (global(key)) {
            return key;
        }
        if (key.startsWith("package:")) {
            return "package";
        }
        if (key.startsWith("mod:")) {
            return "mod";
        }
        return key.equals(draft.targets().getFirst()) ? "screen" : "parent";
    }

    static Component name(ScaleDraft draft, String key) {
        return switch (scope(draft, key)) {
            case "gui", "hud" -> text(key);
            case "mod" -> {
                String modId = key.substring("mod:".length());
                String name = ModList.get().getModContainerById(modId)
                        .map(container -> container.getModInfo().getDisplayName()).orElse(modId);
                yield text("mod", name);
            }
            case "package" -> text("package", key.substring("package:".length()));
            case "parent" -> Component.literal(RuleNames.parent(draft.targets(), key));
            default -> text(screenLabel(key, "screen"));
        };
    }

    private static String screenLabel(String key, String fallback) {
        return switch (key) {
            case "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen" -> "containers";
            case "net.minecraft.client.gui.screens.inventory.InventoryScreen" -> "inventory";
            case "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen" -> "creative";
            case "net.minecraft.client.gui.screens.inventory.ContainerScreen" -> "chests";
            case "net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen" -> "inventories";
            case "net.minecraft.client.gui.screens.Screen" -> "screens";
            case "net.minecraft.client.gui.screens.options.OptionsScreen" -> "options";
            case "net.minecraft.client.gui.screens.ChatScreen" -> "chat";
            case "net.minecraft.client.gui.screens.TitleScreen" -> "main_menu";
            case "net.minecraft.client.gui.screens.PauseScreen" -> "pause";
            default -> fallback;
        };
    }

    static Component source(ScaleDraft draft, String key) {
        return name(draft, key).copy().append(" " + percent(draft, key) + "%");
    }

    static Component mode(ScaleDraft draft, String key, Mode mode) {
        return switch (mode) {
            case FOLLOW -> text("following", name(draft, draft.fallback(key)));
            case GLOBAL -> text("global_only");
            case INDEPENDENT -> text("separate");
        };
    }

    static Component modeHint(ScaleDraft draft, String key) {
        if (draft.mode(key) == Mode.FOLLOW && draft.canFollowGlobal(key)) {
            return text("global_only.tooltip", percent(draft, "gui") + "%");
        }
        if (draft.mode(key) == Mode.INDEPENDENT) {
            String source = draft.fallback(key);
            return text("follow.tooltip", name(draft, source), percent(draft, source) + "%");
        }
        return draft.remembered(key)
                .map(multiplier -> text("restore.tooltip", Math.round(multiplier * 100) + "%"))
                .orElseGet(() -> text("separate.tooltip", percent(draft, key) + "%"));
    }

    static Component details(ScaleDraft draft, String key, Font font) {
        String scope = scope(draft, key);
        if (global(key)) {
            return text("scope." + scope);
        }
        var details = Component.empty();
        if (scope.equals("parent")) {
            String label = screenLabel(key, "parent");
            details.append(text(label).copy().withStyle(ChatFormatting.YELLOW)).append("\n");
            scope = switch (label) {
                case "screens" -> "base";
                case "inventories", "containers" -> label;
                default -> "parent";
            };
        }
        details.append(text("scope." + scope));
        if (draft.mode(key) != Mode.INDEPENDENT) {
            details.append("\n").append(text("inherited", percent(draft, key) + "%"));
        }
        String identifier = key.substring(key.indexOf(':') + 1);
        Component path = scope.equals("mod") ? text("mod_id", identifier)
                : Component.literal(RuleNames.wrappedPath(identifier, TOOLTIP_WIDTH, font::width));
        return details.append("\n").append(path.copy().withStyle(ChatFormatting.GRAY));
    }
}
