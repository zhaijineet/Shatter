package net.zhaiji.shatter.client.screen;

import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.client.hud.HudBox;
import net.zhaiji.shatter.client.hud.HudLayers;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudRule;
import net.zhaiji.shatter.client.hud.HudRule.Link;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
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
                ? text("kind.layer", HudPanelList.mod(id)) : text("kind.child", HudPanelList.mod(id), HudPanel.name(container, ""));
        boolean live = group ? layout.members(id).stream().anyMatch(HudLayers::displayed) : HudLayers.displayed(id);
        boolean preview = group ? layout.members(id).stream().anyMatch(HudLayers::previewing) : HudLayers.previewing(id);
        String state = layout.hidden(id) ? "hidden" : live ? "live" : preview ? "preview" : "absent";
        List<Component> information = new ArrayList<>();
        information.add(type);
        information.add(text("state." + state));
        HudBox current = space.box(layout, id);
        if (current != null) {
            information.add(text("info.current", describe(current)));
        }
        information.add(text("info.scale", number(space.scale(layout, id) * 100)));
        if (initial.link() != Link.NONE && (rule.link() != initial.link() || !rule.parent().equals(initial.parent()))) {
            information.add(text("info.initial", relation(layout, initial)));
        }
        if (rule.link() != Link.NONE) {
            information.add(text("info.binding", relation(layout, rule)));
            if (!editor.available(rule.parent())) {
                information.add(text("binding.missing"));
            }
        } else if (layout.detached(id)) {
            information.add(text("binding.detached"));
        }
        information.add(text("info.id", id));
        if (container != null) {
            information.add(text("info.container", container));
        }
        String origin = group ? "group" : HudLayers.origin(id).name().toLowerCase(Locale.ROOT);
        information.add(text("origin." + origin));
        HudBox source = space.source(layout, id);
        if (source != null && !source.equals(current)) {
            information.add(text("info.raw", describe(source)));
        }
        return information;
    }

    private static Component relation(HudLayout layout, HudRule rule) {
        Component mode = rule.link() == Link.GROUP ? text("group") : HudPanel.mode(rule.link());
        return text("follow_status", mode, HudPanel.name(rule.parent(), layout.groupName(rule.parent())));
    }

    private static Component describe(HudBox box) {
        return Component.literal(number(box.width()) + " × " + number(box.height()) + "  (" + number(box.left()) + ", " + number(box.top()) + ")");
    }

    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
