package net.zhaiji.shardui.client.scale;

import net.zhaiji.shardui.client.hud.HudHistory;
import net.zhaiji.shardui.client.hud.HudLayout;
import net.zhaiji.shardui.client.scale.ScaleDraft.Mode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class RuleTests {
    private static class Base {
    }

    private static class Parent extends Base {
    }

    private static final class Child extends Parent {
    }

    public static void run() {
        priority();
        baseClassAndDefault();
        sharingAndFallback();
        draftPriority();
        rememberIndependentValues();
        history();
        followGlobal();
        globalSessions();
        profileScopes();
        multipleGuiTargets();
        chatFallback();
        mergeAndCancel();
        preserveUnrelatedEntries();
        invalidEntries();
    }

    private static void priority() {
        ScreenIdentity screen = ScreenIdentity.of(Child.class, Base.class, "example", false);
        List<String> targets = List.of(
                Child.class.getName(), Parent.class.getName(), Base.class.getName(),
                "package:net.zhaiji.shardui.client.scale", "package:net.zhaiji.shardui.client",
                "package:net.zhaiji.shardui", "package:net.zhaiji", "package:net", "mod:example", "gui"
        );
        expect(targets, screen.targets());
        RuleSet bounded = new RuleSet(List.of("java.lang.Object=1.1", "package:net=0.75"));
        expect("package:net", bounded.match(screen, null));
        expect(targets, bounded.targets(screen));
        List<String> entries = new ArrayList<>();
        for (int index = targets.size() - 2; index >= 0; index--) {
            entries.add(targets.get(index) + "=1.25");
        }
        for (int index = 0; index < targets.size() - 1; index++) {
            String key = targets.get(index);
            RuleSet rules = new RuleSet(entries);
            expect(key, rules.match(screen, null));
            expect(targets.get(index + 1), rules.match(screen, key));
            entries = RuleSet.edit(entries, key, null);
        }
        expect("gui", new RuleSet(entries).match(screen, null));
    }

    private static void baseClassAndDefault() {
        String base = Base.class.getName();
        ScreenIdentity screen = ScreenIdentity.of(Child.class, Base.class, "example", false);
        ScaleDraft draft = new ScaleDraft(screen, new RuleSet(List.of(base + "=0.85", "package:net=1.2", "mod:example=0.9")), 1.1, 0.75, 2, 1);
        draft.set("gui", 1.25);
        expect(base, draft.match());
        expect(0.85, draft.value(Child.class.getName()));
        draft.follow(base);
        expect("package:net", draft.match());
        draft.follow("package:net");
        expect("mod:example", draft.match());
        draft.follow("mod:example");
        expect("gui", draft.match());
        expect(1.25, draft.value(Child.class.getName()));
    }

    private static void sharingAndFallback() {
        ScreenIdentity first = ScreenIdentity.of(new Child().getClass(), Base.class, "example", false);
        ScreenIdentity second = ScreenIdentity.of(new Child().getClass(), Base.class, "example", false);
        ScreenIdentity unknown = ScreenIdentity.of(Child.class, Base.class, null, false);
        ScreenIdentity chat = ScreenIdentity.of(Child.class, Base.class, null, true);
        RuleSet rules = new RuleSet(List.of("package:net.zhaiji.shardui.client.sca=2", "mod:example=0.75"));
        expect("mod:example", rules.match(first, null));
        expect(rules.match(first, null), rules.match(second, null));
        expect("gui", rules.match(unknown, null));
        expect("hud", rules.match(chat, null));
        expect(List.of("hud"), ScreenIdentity.HUD.targets());
        expect("hud", rules.match(ScreenIdentity.HUD, null));

        String key = Child.class.getName();
        RuleSet explicit = new RuleSet(List.of(key + "=1.0", "mod:example=0.85"));
        expect(key, explicit.match(chat, null));
        expect("hud", explicit.match(chat, key));
        expect(new ScaleValue(1.0), explicit.override(explicit.match(first, null)));
        expect(new ScaleValue(0.85), explicit.override(explicit.match(first, key)));
    }

    private static void draftPriority() {
        String child = Child.class.getName();
        String parent = Parent.class.getName();
        String base = Base.class.getName();
        ScreenIdentity screen = ScreenIdentity.of(Child.class, Base.class, "example", false);
        RuleSet rules = new RuleSet(List.of(
                parent + "=0.85", base + "=1.25", "package:net=1.4", "package:net.zhaiji=1.3", "mod:example=1.5"
        ));
        ScaleDraft draft = new ScaleDraft(screen, rules, 0.95, 0.75, 3, 2);
        expect(screen.targets(), draft.targets());
        expect(parent, draft.match());
        expect(parent, draft.fallback(child));
        expect(0.85, draft.value(child));
        expect(false, draft.explicit(child));
        expect(base, rules.match(screen, parent));
        expect("package:net.zhaiji", rules.match(screen, base));
        expect("package:net", draft.fallback("package:net.zhaiji"));
        expect("mod:example", draft.fallback("package:net"));
        expect("gui", draft.fallback("mod:example"));

        draft.set(child, 1.0);
        draft.follow(parent);
        expect(child, draft.match());
        expect(base, draft.fallback(parent));
        expect(1.25, draft.value(parent));
        expect(1.0, draft.value(child));
        draft.follow(child);
        expect(base, draft.match());
        draft.set("package:net.zhaiji", 1.65);
        expect(1.25, draft.value(child));
        draft.follow(base);
        expect("package:net.zhaiji", draft.match());
        expect(1.65, draft.value(child));
        expect(1.4, draft.value("package:net"));
        draft.follow("package:net.zhaiji");
        draft.follow("package:net");
        expect("mod:example", draft.match());
        draft.follow("mod:example");
        expect("gui", draft.match());
        expect(0.95, draft.value(child));
    }

    private static void rememberIndependentValues() {
        String child = Child.class.getName();
        String parent = Parent.class.getName();
        ScreenIdentity screen = ScreenIdentity.of(Child.class, Base.class, "example", false);
        RuleSet empty = new RuleSet(List.of());
        ScaleDraft draft = new ScaleDraft(screen, empty, 1.0, 0.75, 2, 1);
        draft.set(child, 1.5);
        draft.follow(child);
        draft.follow(child);
        expect("gui", draft.match());
        expect(1.0, draft.value(child));
        expect(1.5, draft.remembered(child).orElseThrow());
        expect(false, draft.changed());
        expect(Map.of(), draft.changes());
        draft.separate(child);
        expect(1.5, draft.value(child));
        expect(Map.of(child, new ScaleValue(1.5)), draft.changes());
        draft.follow(child);
        draft.set("gui", 1.25);
        draft.separate(parent);
        expect(1.25, draft.value(parent));
        draft.set(parent, 0.85);
        expect(0.85, draft.value(child));
        draft.follow(parent);
        draft.set("package:net", 1.1);
        draft.follow("package:net");
        draft.set("mod:example", 0.9);
        draft.follow("mod:example");
        expect(Map.of("gui", new ScaleValue(1.25)), draft.changes());
        draft.separate("mod:example");
        draft.separate("package:net");
        draft.separate(parent);
        draft.separate(child);
        expect(Map.of("gui", new ScaleValue(1.25), child, new ScaleValue(1.5), parent, new ScaleValue(0.85),
                "package:net", new ScaleValue(1.1), "mod:example", new ScaleValue(0.9)), draft.changes());
        draft.follow(child);
        draft.set(child, 1.0);
        draft.follow(child);
        draft.separate(child);
        expect(1.0, draft.value(child));
        expect(false, draft.remembered(child).isPresent());

        List<String> saved = List.of(child + "=0.85246813579");
        ScaleDraft existing = new ScaleDraft(screen, new RuleSet(saved), 1.0, 0.75, 2, 1);
        existing.follow(child);
        existing.separate(child);
        expect(false, existing.changed());
        existing.set(child, 1.5);
        existing.follow(child);
        List<String> applied = RuleSet.edit(saved, existing.changes());
        expect(List.of(), applied);
        ScaleDraft reopened = new ScaleDraft(screen, new RuleSet(applied), 1.0, 0.75, 2, 1);
        reopened.separate(child);
        expect(1.0, reopened.value(child));
        ScaleDraft cancelled = new ScaleDraft(screen, new RuleSet(saved), 1.0, 0.75, 2, 1);
        expect(0.85246813579, cancelled.value(child));
    }

    private static void history() {
        String child = Child.class.getName();
        String parent = Parent.class.getName();
        ScreenIdentity screen = ScreenIdentity.of(Child.class, Base.class, "example", false);
        ScaleDraft draft = new ScaleDraft(screen, new RuleSet(List.of(parent + "=0.85")), 1.1, 0.75, 3, 2);
        draft.beginDrag(child);
        draft.set(child, 1.25);
        draft.set(child, 1.5);
        draft.set(child, 1.75);
        draft.endDrag(true);
        expect(child, draft.undo().orElseThrow());
        expect(Mode.FOLLOW, draft.mode(child));
        expect(parent, draft.match());
        expect(false, draft.changed());
        draft.beginDrag(child);
        draft.set(child, 2.0);
        draft.endDrag(false);
        expect(false, draft.changed());
        expect(child, draft.redo().orElseThrow());
        expect(1.75, draft.value(child));

        draft.setMode(child, Mode.GLOBAL);
        draft.setSize(false, 0);
        draft.set("gui", 1.4);
        expect(1.4, draft.value(child));
        expect("gui", draft.undo().orElseThrow());
        expect(1.1, draft.value(child));
        draft.undo();
        expect(3, draft.size(false));
        expect(2, draft.size(true));
        expect(Mode.GLOBAL, draft.mode(child));
        expect(1.75, draft.remembered(child).orElseThrow());
        draft.undo();
        expect(1.75, draft.value(child));
        expect(false, draft.remembered(child).isPresent());
        draft.redo();
        draft.redo();
        expect(0, draft.size(false));
        draft.setMode(child, Mode.INDEPENDENT);
        draft.redo();
        expect(1.75, draft.value(child));
        expect(1.1, draft.value("gui"));

        ScaleDraft hud = new ScaleDraft(ScreenIdentity.HUD, new RuleSet(List.of()), 1.1, 0.75, 3, -1);
        hud.setSize(true, 2);
        hud.setSize(true, 2);
        hud.set("hud", 0.75);
        hud.beginDrag("hud");
        hud.set("hud", 2.0);
        hud.set("hud", 0.75);
        hud.endDrag(true);
        hud.undo();
        expect(false, hud.changed());
        hud.redo();
        expect(2, hud.size(true));
        expect(3, hud.size(false));

        HudHistory layout = new HudHistory(HudLayout.DEFAULT);
        String hotbar = "minecraft:hotbar";
        layout.change(layout.current().toggleLock(hotbar), "", 1);
        hud.set("hud", 1.25);
        layout.undo();
        expect(1.25, hud.value("hud"));
        expect(HudLayout.DEFAULT, layout.current());
        hud.undo();
        expect(0.75, hud.value("hud"));
        layout.redo();
        expect(true, layout.current().locked(hotbar));
        expect(0.75, hud.value("hud"));
        hud.redo();
        expect(1.25, hud.value("hud"));
        expect(true, layout.current().locked(hotbar));
        layout.undo();
        layout.change(layout.current().toggleLock(hotbar), "", 2);
        expect(false, layout.canRedo());
    }

    private static void followGlobal() {
        String child = Child.class.getName();
        String parent = Parent.class.getName();
        ScreenIdentity screen = ScreenIdentity.of(Child.class, Base.class, "example", false);
        List<String> entries = List.of(parent + "=0.85", "mod:example=1.2", "future:custom=5");
        ScaleDraft draft = new ScaleDraft(screen, new RuleSet(entries), 0.85, 0.75, 2, 1);
        expect(Mode.FOLLOW, draft.mode(child));
        expect(true, draft.canFollowGlobal(child));
        expect(false, draft.canFollowGlobal("mod:example"));
        draft.setMode("mod:example", Mode.GLOBAL);
        draft.setMode("gui", Mode.GLOBAL);
        draft.setMode("hud", Mode.GLOBAL);
        expect(false, draft.changed());
        draft.set(child, 1.5);
        draft.setMode(child, Mode.FOLLOW);
        draft.setMode(child, Mode.GLOBAL);
        expect(child, draft.match());
        expect(Mode.GLOBAL, draft.mode(child));
        expect(Map.of(child, ScaleValue.GLOBAL), draft.changes());
        expect(0.85, draft.value(child));
        List<String> saved = RuleSet.edit(entries, draft.changes());
        expect(List.of(parent + "=0.85", "mod:example=1.2", "future:custom=5", child + "=global"), saved);
        draft.set("gui", 1.25);
        expect(1.25, draft.value(child));
        expect(0.85, draft.value(parent));
        draft.setMode(child, Mode.INDEPENDENT);
        expect(1.5, draft.value(child));
        draft.setMode(child, Mode.FOLLOW);
        expect(0.85, draft.value(child));

        ScaleDraft reopened = new ScaleDraft(screen, new RuleSet(saved), 1.1, 0.75, 2, 1);
        expect(false, reopened.changed());
        expect(1.1, reopened.value(child));
        reopened.follow(parent);
        reopened.follow("mod:example");
        expect(true, reopened.canFollowGlobal(child));
        expect(Mode.GLOBAL, reopened.mode(child));
        reopened.set(parent, 0.7);
        expect(1.1, reopened.value(child));
        reopened.setMode(child, Mode.INDEPENDENT);
        expect(1.1, reopened.value(child));
        reopened.follow(child);
        expect(0.7, reopened.value(child));
        expect(List.of("future:custom=5", parent + "=0.7"), RuleSet.edit(saved, reopened.changes()));

        ScaleDraft shared = new ScaleDraft(screen, new RuleSet(entries), 1.1, 0.75, 2, 1);
        shared.setMode("package:net", Mode.GLOBAL);
        expect(parent, shared.match());
        shared.setMode(parent, Mode.GLOBAL);
        expect(parent, shared.match());
        expect(1.1, shared.value(child));
        shared.follow(parent);
        expect("package:net", shared.match());
        shared.set("gui", 1.35);
        expect(1.35, shared.value(child));
        shared.follow("package:net");
        expect(1.2, shared.value(child));
        shared.follow("mod:example");
        expect(false, shared.canFollowGlobal(child));
        shared.setMode(child, Mode.GLOBAL);
        expect(Mode.FOLLOW, shared.mode(child));

        RuleSet mixed = new RuleSet(List.of(" " + child + " = global ", child + "=1.5", parent + "=0.7", parent + "=global",
                "package:net=global", "mod:example=global", "gui=global", "hud=global"));
        expect(ScaleValue.GLOBAL, mixed.override(child));
        expect(new ScaleValue(0.7), mixed.override(parent));
        expect(ScaleValue.GLOBAL, mixed.override("package:net"));
        expect(null, mixed.override("mod:example"));
        expect(null, mixed.override("gui"));
        expect(null, mixed.override("hud"));
        ScreenIdentity chat = ScreenIdentity.of(Child.class, Base.class, "example", true);
        ScaleDraft chatDraft = new ScaleDraft(chat, mixed, 1.25, 0.75, 2, 1);
        expect(1.25, chatDraft.value(child));
        chatDraft.follow(child);
        chatDraft.follow(parent);
        chatDraft.follow("package:net");
        expect("hud", chatDraft.match());
        expect(false, chatDraft.canFollowGlobal(child));
        expect(0.75, chatDraft.value(child));
    }

    private static void profileScopes() {
        RuleSet rules = new RuleSet(List.of("hud=2"));
        ScaleDraft first = new ScaleDraft(ScreenIdentity.HUD, rules, 1.1, 1.25, 2, 3);
        ScaleDraft second = new ScaleDraft(ScreenIdentity.HUD, rules, 1.1, 1.0, 2, 3);
        expect(false, first.canFollowGlobal("hud"));
        first.follow("hud");
        first.setMode("hud", Mode.GLOBAL);
        expect(Mode.INDEPENDENT, first.mode("hud"));
        expect(1.25, first.value("hud"));
        expect(false, first.changed());
        first.set("hud", 1.5);
        expect(Map.of("hud", new ScaleValue(1.5)), first.changes());
        expect(1.0, second.value("hud"));
        second.setSize(true, 0);
        first.syncHudSize(second.size(true));
        ScalePreview preview = ScalePreview.of(null, first, first.match());
        expect("hud", first.undo().orElseThrow());
        expect(1.5, preview.hudMultiplier());
        expect(0, preview.hudSize());
        expect(1.25, ScalePreview.of(null, first, first.match()).hudMultiplier());
        expect(false, first.changed("hud"));
        expect(true, first.hudSizeChanged());
        expect(0, first.size(true));
        first.syncHudSize(4);
        expect("hud", first.redo().orElseThrow());
        expect(1.5, first.value("hud"));
        expect(4, first.size(true));
        first.setSize(true, 2);
        first.undo();
        expect(4, first.size(true));
        expect(1.5, first.value("hud"));
        first.syncHudSize(3);
        first.undo();
        expect(false, first.changed());

        first.setSize(true, 4);
        first.set("hud", 1.6);
        first.set("hud", 1.7);
        first.undo();
        first.acceptHudMultiplier(1.8);
        first.redo();
        expect(1.8, first.value("hud"));
        expect(false, first.changed("hud"));
        first.undo();
        expect(3, first.size(true));
        expect(false, first.changed());
        first.redo();
        expect(4, first.size(true));
        expect(1.8, first.value("hud"));

        // 捕捉期间设置页改了全局尺寸。显式草稿保留，未改动时跟随新设置。
        first.resumeHudSize(2, first.hudSizeOverride());
        expect(4, first.size(true));
        first.undo();
        expect(2, first.size(true));
        expect(false, first.changed());
        int inherited = first.hudSizeOverride();
        first.resumeHudSize(1, inherited);
        second.resumeHudSize(1, inherited);
        expect(1, first.size(true));
        expect(1, second.size(true));
        expect(false, second.changed());
        first.setSize(true, 0);
        first.undo();
        first.acceptHudMultiplier(1.9);
        first.redo();
        expect(0, first.hudSizeOverride());
        expect(1.9, first.value("hud"));
    }

    private static void globalSessions() {
        RuleSet rules = new RuleSet(List.of("gui=3", "hud=4", "future:custom=2"));
        ScaleDraft hud = new ScaleDraft(ScreenIdentity.HUD, rules, 1.1, 0.9, 3, -1);
        ScaleDraft gui = new ScaleDraft(ScreenIdentity.GUI, rules, 1.1, 0.9, 3, 2);
        expect(List.of("hud"), hud.targets());
        expect(List.of("gui"), gui.targets());
        expect("hud", hud.match());
        expect("gui", gui.match());
        for (String key : List.of("hud", "gui")) {
            hud.follow(key);
            gui.follow(key);
            expect(true, hud.explicit(key));
            expect(true, gui.explicit(key));
            expect(key, hud.fallback(key));
            expect(key, gui.fallback(key));
        }
        hud.set("hud", Double.NaN);
        gui.set("gui", 4.01);
        hud.set(Child.class.getName(), 2.0);
        hud.setSize(true, -1);
        hud.set("gui", 1.5);
        gui.set("hud", 0.7);
        hud.setSize(false, 4);
        gui.setSize(true, 4);
        expect(false, hud.changed());
        expect(false, gui.changed());
        expect(3, hud.size(true));
        expect(0.9, hud.value("hud"));
        expect(1.1, gui.value("gui"));

        hud.setSize(true, 0);
        gui.setSize(false, 4);
        expect(true, hud.hudSizeChanged());
        expect(false, hud.guiSizeChanged());
        expect(true, gui.guiSizeChanged());
        expect(false, gui.hudSizeChanged());
        expect(0, hud.size(true));
        expect(3, hud.size(false));
        expect(4, gui.size(false));
        expect(2, gui.size(true));
        expect(Map.of(), hud.changes());
        expect(Map.of(), gui.changes());
        hud.setSize(true, 3);
        gui.setSize(false, 3);
        expect(false, hud.changed());
        expect(false, gui.changed());

        hud.set("hud", 0.8);
        gui.set("gui", 1.25);
        expect(1.1, hud.value("gui"));
        expect(0.9, gui.value("hud"));
        expect(Map.of("hud", new ScaleValue(0.8)), hud.changes());
        expect(Map.of("gui", new ScaleValue(1.25)), gui.changes());
    }

    private static void multipleGuiTargets() {
        String child = Child.class.getName();
        ScreenIdentity screen = ScreenIdentity.of(Child.class, Base.class, "example", false);
        ScaleDraft draft = new ScaleDraft(screen, new RuleSet(List.of()), 1.1, 0.9, 3, 2);
        draft.set("hud", 0.7);
        draft.setSize(true, 4);
        expect(false, draft.changed());
        draft.set(child, 1.2);
        draft.set("package:net", 1.3);
        draft.set("mod:example", 1.4);
        draft.set("gui", 1.5);
        draft.setSize(false, 4);
        expect(Map.of(child, new ScaleValue(1.2), "package:net", new ScaleValue(1.3),
                "mod:example", new ScaleValue(1.4), "gui", new ScaleValue(1.5)), draft.changes());
        expect(4, draft.size(false));
        expect(2, draft.size(true));
        expect(0.9, draft.value("hud"));
    }

    private static void chatFallback() {
        String child = Child.class.getName();
        ScreenIdentity chat = ScreenIdentity.of(Child.class, Base.class, null, true);
        ScaleDraft draft = new ScaleDraft(chat, new RuleSet(List.of()), 1.1, 0.9, 3, 2);
        expect(child, draft.targets().getFirst());
        expect(false, draft.targets().contains("hud"));
        expect(false, draft.targets().contains("gui"));
        expect("hud", draft.match());
        expect(0.9, draft.value(child));
        draft.set("gui", 1.5);
        draft.set("hud", 0.7);
        draft.setSize(true, 4);
        expect(false, draft.changed());
        expect(2, draft.size(true));
        expect(1.1, draft.value("gui"));
        expect(0.9, draft.value("hud"));
        draft.set(child, 1.0);
        expect(child, draft.match());
        expect("hud", draft.fallback(child));
        expect(Map.of(child, new ScaleValue(1.0)), draft.changes());
        draft.follow(child);
        expect("hud", draft.match());
        expect(0.9, draft.value(child));
        expect(false, draft.changed());
        expect(Map.of(), draft.changes());
        draft.separate(child);
        expect(1.0, draft.value(child));
        expect(0.9, draft.value("hud"));
    }

    private static void mergeAndCancel() {
        String child = Child.class.getName();
        String parent = Parent.class.getName();
        ScreenIdentity screen = ScreenIdentity.of(Child.class, Base.class, "example", false);
        List<String> entries = List.of(
                "future:example=1", parent + "=bad", " " + parent + " = 0.85246813579 ", parent + "=2",
                child + "=NaN", "hud=0.5", "gui=0.8", "java.lang.Object=1.1", " package:net = 1.33333 ", "mod:example=1.2"
        );
        RuleSet rules = new RuleSet(entries);
        ScaleDraft draft = new ScaleDraft(screen, rules, 1.1, 0.9, 3, 2);
        expect(false, draft.targets().contains("java.lang.Object"));
        expect(false, draft.changed());
        draft.set(child, draft.value(child));
        expect(true, draft.changed());
        expect(true, draft.explicit(child));
        draft.follow(child);
        draft.follow(parent);
        draft.set(parent, 0.85246813579);
        expect(false, draft.changed());
        expect(Map.of(), draft.changes());

        draft.set(child, draft.value(child));
        draft.follow(parent);
        draft.set("mod:example", 1.0);
        expect(0.85246813579, draft.value(child));
        expect("package:net", draft.fallback(child));
        expect(parent, rules.match(screen, null));
        ScaleDraft reopened = new ScaleDraft(screen, rules, 1.1, 0.9, 3, 2);
        expect(false, reopened.changed());
        expect(parent, reopened.match());
        expect(1.2, reopened.value("mod:example"));

        List<String> latest = new ArrayList<>(entries);
        latest.add("unrelated.Screen=0.8");
        List<String> merged = RuleSet.edit(latest, draft.changes());
        expect(List.of(
                "future:example=1", parent + "=bad", child + "=NaN", "hud=0.5", "gui=0.8", "java.lang.Object=1.1",
                " package:net = 1.33333 ", "unrelated.Screen=0.8", child + "=0.85246813579", "mod:example=1.0"
        ), merged);
        RuleSet saved = new RuleSet(merged);
        expect(draft.match(), saved.match(screen, null));
        expect(draft.fallback(child), saved.match(screen, child));
        expect(new ScaleValue(draft.value(child)), saved.override(child));
        expect(null, saved.override(parent));
    }

    private static void preserveUnrelatedEntries() {
        String key = "net.minecraft.client.gui.screens.inventory.InventoryScreen";
        List<String> entries = new ArrayList<>(List.of(
                "future:example=2", key + "=bad", " " + key + " = 0.9 ", "not a rule", key + "=3", "mod:example=4"
        ));
        RuleSet rules = new RuleSet(entries);
        List<String> replacement = RuleSet.edit(entries, key, 1.0);
        entries.clear();
        expect(new ScaleValue(0.9), rules.override(key));
        expect(new ScaleValue(4.0), rules.override("mod:example"));
        expect(new ScaleValue(1.0), new RuleSet(replacement).override(key));
        List<String> reset = RuleSet.edit(replacement, key, null);
        expect(List.of("future:example=2", key + "=bad", "not a rule", "mod:example=4"), reset);
        expect(null, new RuleSet(reset).override(key));
    }

    private static void invalidEntries() {
        String key = "example.Screen";
        for (String value : List.of("", "0", "-1", "0.249", "4.001", "NaN", "-Infinity", "Infinity", "text", "1=2")) {
            expect(null, new RuleSet(List.of(key + "=" + value)).override(key));
        }
        for (String invalid : List.of("", "package:", "package:abc.", "mod:", "future:name", "gui", "hud")) {
            expect(null, new RuleSet(List.of(invalid + "=1.25")).override(invalid));
        }
        expect(new ScaleValue(0.25), new RuleSet(List.of(key + "=0.25")).override(key));
        expect(new ScaleValue(4.0), new RuleSet(List.of(key + "=4")).override(key));
    }

    private static void expect(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
