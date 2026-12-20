package net.zhaiji.shatter.client.screen;

import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudRule;
import net.zhaiji.shatter.client.hud.HudRule.Link;
import net.zhaiji.shatter.client.hud.HudSpace.RestoreStatus;

import static net.zhaiji.shatter.client.screen.HudPanel.text;

/**
 * 区分当前直接跟随和默认直接跟随，避免从旧目标一侧解除玩家的新关系。
 */
record HudRelation(String id, RestoreStatus detach, RestoreStatus restore) {
    static HudRelation inspect(HudEditor editor, String id, boolean fromParent) {
        HudLayout layout = editor.layout();
        HudRule rule = layout.rule(id);
        HudRule initial = HudRule.initial(id);
        boolean current = editor.following(id) && (!fromParent || rule.parent().equals(editor.primary()));
        boolean registered = initial.link() != Link.NONE && (!fromParent || initial.parent().equals(editor.primary()));
        RestoreStatus detach = RestoreStatus.UNCHANGED;
        if (current) {
            if (!editor.available(id)) {
                detach = RestoreStatus.UNAVAILABLE;
            } else if (layout.relationLocked(id)) {
                detach = RestoreStatus.LOCKED;
            } else if (!editor.space().canDetach(layout, id)) {
                detach = RestoreStatus.UNMEASURED;
            } else {
                detach = RestoreStatus.READY;
            }
        }
        RestoreStatus restore = registered ? editor.space().restoreStatus(layout, id) : RestoreStatus.UNCHANGED;
        if (restore == RestoreStatus.READY && (!editor.available(id) || !editor.available(initial.parent()))) {
            restore = RestoreStatus.UNAVAILABLE;
        }
        return new HudRelation(id, detach, restore);
    }

    static Component label(HudLayout layout, String parent, String id) {
        Component name = HudPanel.name(id, layout.groupName(id));
        HudRule rule = layout.rule(id);
        if (rule.link() == Link.NONE) {
            return text("relation.detached", name);
        }
        if (rule.link() == Link.GROUP) {
            return text("relation.group", name, HudPanel.name(rule.parent(), layout.groupName(rule.parent())));
        }
        if (!parent.equals(rule.parent())) {
            return text("relation.redirected", name, HudPanel.name(rule.parent(), layout.groupName(rule.parent())));
        }
        return HudPanel.follower(name, rule);
    }

    static boolean replaces(HudLayout layout, String id) {
        HudRule rule = layout.rule(id);
        HudRule initial = HudRule.initial(id);
        return (rule.link() == Link.FOLLOW || rule.link() == Link.FULL)
                && (rule.link() != initial.link() || !rule.parent().equals(initial.parent()));
    }

    boolean hasLink() {
        return detach != RestoreStatus.UNCHANGED;
    }

    boolean canDetach() {
        return detach == RestoreStatus.READY;
    }

    boolean canRestore() {
        return restore == RestoreStatus.READY;
    }

    boolean changedDefault() {
        return restore != RestoreStatus.UNCHANGED;
    }

    Component hint(boolean restoring) {
        RestoreStatus status = restoring ? restore : detach;
        if (status == RestoreStatus.UNCHANGED) {
            return text(restoring ? "relation.unchanged" : "relation.not_following");
        }
        if (status == RestoreStatus.UNMEASURED && !restoring) {
            return text("detach_unavailable");
        }
        return status == RestoreStatus.READY ? text(restoring ? "restore_binding" : "relation.unlink") : reason(status);
    }

    static Component reason(RestoreStatus status) {
        return text(switch (status) {
            case LOCKED -> "relation.locked";
            case GROUPED -> "relation.grouped";
            case UNAVAILABLE -> "relation.unavailable";
            case CYCLE -> "cycle";
            case SCALE -> "binding_scale_limit";
            case UNMEASURED -> "relation.unmeasured";
            case UNCHANGED -> "relation.unchanged";
            case READY -> "restore_binding";
        });
    }
}
