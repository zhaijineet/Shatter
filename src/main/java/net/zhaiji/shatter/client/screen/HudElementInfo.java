package net.zhaiji.shatter.client.screen;

import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.client.hud.HudBox;
import net.zhaiji.shatter.client.hud.HudLayers;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudRule;
import net.zhaiji.shatter.client.hud.HudRule.Link;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

import static net.zhaiji.shatter.client.screen.HudPanel.text;

final class HudElementInfo {
    private HudElementInfo() {}

    static List<Component> describe(HudEditor editor, String id) {
        var layout = editor.layout();
        var space = editor.space();
        var rule = layout.rule(id);
        var initial = HudRule.initial(id);
        boolean group = HudLayout.isGroup(id);
        String container = HudLayers.container(id);
        Component type = group ? text("kind.group", layout.members(id).size()) : container == null
                ? text("kind.layer", HudPanelList.mod(id)) : text("kind.child", HudPanelList.mod(id), container);
        boolean live = group ? layout.members(id).stream().anyMatch(HudLayers::displayed) : HudLayers.displayed(id);
        boolean preview = group ? layout.members(id).stream().anyMatch(HudLayers::previewing) : HudLayers.previewing(id);
        String state = layout.hidden(id) ? "hidden" : live ? "live" : preview ? "preview" : "absent";
        String origin = group ? "group" : HudLayers.origin(id).name().toLowerCase(Locale.ROOT);
        boolean missing = rule.link() != Link.NONE && !editor.available(rule.parent());
        String binding = missing ? "missing" : layout.detached(id) ? "detached"
                : rule.link() == initial.link() && rule.parent().equals(initial.parent()) ? "default" : "custom";
        return List.of(Component.literal(id), type, text("state." + state), text("origin." + origin),
                text("info.raw", describe(space.source(layout, id))),
                text("info.current", describe(space.box(layout, id))), text("info.scale", number(space.scale(layout, id) * 100)),
                text("info.initial", relation(layout, initial)), text("info.binding", relation(layout, rule)), text("binding." + binding));
    }

    private static Component relation(HudLayout layout, HudRule rule) {
        if (rule.link() == Link.NONE) {
            return text("follow_none");
        }
        Component mode = rule.link() == Link.GROUP ? text("group") : HudPanel.mode(rule.link());
        return text("follow_status", mode, HudPanel.name(rule.parent(), layout.groupName(rule.parent())));
    }

    private static Component describe(HudBox box) {
        if (box == null) {
            return text("info.unavailable");
        }
        return Component.literal(number(box.width()) + " × " + number(box.height()) + "  (" + number(box.left()) + ", " + number(box.top()) + ")");
    }

    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
