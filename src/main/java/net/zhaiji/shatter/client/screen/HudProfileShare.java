package net.zhaiji.shatter.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudLayoutJson;
import net.zhaiji.shatter.client.hud.HudProfile;
import net.zhaiji.shatter.client.hud.HudProfiles;
import net.zhaiji.shatter.client.hud.HudProfiles.Mode;
import net.zhaiji.shatter.client.hud.HudProfiles.Preview;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

import static net.zhaiji.shatter.client.screen.HudProfilesScreen.name;
import static net.zhaiji.shatter.client.screen.HudProfilesScreen.scale;
import static net.zhaiji.shatter.client.screen.HudProfilesScreen.text;

final class HudProfileShare {
    private final HudProfilesScreen screen;
    private final HudProfile profile;
    private final Set<String> selected = new HashSet<>();
    private String query = "";
    private boolean includeMultiplier;
    private Mode mode;
    private boolean removeMissing;
    private Component warning;

    HudProfileShare(HudProfilesScreen screen, HudProfile profile) {
        this.screen = screen;
        this.profile = profile;
    }

    void clean() {
        Set<String> missing = HudProfiles.missing(this.profile.id());
        if (missing.isEmpty()) {
            this.screen.notice(text("clean.empty"));
            return;
        }
        this.screen.open(() -> {
            this.screen.header(text("clean"), text("clean.hint", name(this.profile), missing.size()));
            HudProfileList list = this.screen.list(1);
            missing.stream().sorted().forEach(id -> list.add(element(id), Component.literal(id)));
            this.screen.button(0, 0, 2, CommonComponents.GUI_CANCEL, this.screen::onClose);
            this.screen.button(0, 1, 2, text("clean"), () -> this.screen.confirm(text("clean"),
                    text("clean.confirm", name(this.profile), missing.size()), () -> {
                        HudProfiles.clean(this.profile.id());
                        this.screen.home(this.profile.id());
                    }));
        });
    }

    private static Component element(String id) {
        return HudPanel.name(id, "").copy().append(Component.literal(" · " + HudPanelList.mod(id)).withStyle(ChatFormatting.GRAY));
    }

    void export() {
        List<String> ids = HudProfiles.ids(this.profile.id()).stream().sorted().toList();
        this.selected.addAll(ids);
        this.screen.open(() -> this.exportOptions(ids));
    }

    private void exportOptions(List<String> ids) {
        HudShareList list = this.screen.shareList(4);
        var search = this.screen.input(3, text("export.search"), this.query, 256, query -> {
            this.query = query;
            list.filter(query);
        });
        search.setTooltip(Tooltip.create(HudPanel.text("search_hint")));
        search.setTooltipDelay(Duration.ofMillis(650));
        Button all = this.screen.button(2, 0, 2, text("export.all"), () -> list.selectMatches(true));
        Button none = this.screen.button(2, 1, 2, text("export.none"), () -> list.selectMatches(false));
        list.populate(this.profile.layout(), ids, this.selected, () -> {
            this.screen.header(text("export.title", name(this.profile), this.selected.size(), ids.size()), text("export.hint"));
            all.active = list.canSelectMatches(true);
            none.active = list.canSelectMatches(false);
            all.setMessage(text(this.query.isBlank() ? "export.all" : "export.all_matches"));
            none.setMessage(text(this.query.isBlank() ? "export.none" : "export.no_matches"));
        });
        list.filter(this.query);
        Component scaleLabel = text(this.screen.scaleChanged(this.profile) ? "export.saved_scale" : "export.scale", scale(this.profile.multiplier()));
        this.screen.cycle(1, scaleLabel, CycleButton.onOffBuilder(this.includeMultiplier), value -> this.includeMultiplier = value);
        this.screen.button(0, 0, 3, CommonComponents.GUI_BACK, this.screen::onClose);
        this.screen.button(0, 1, 3, text("export.file"), () -> this.write(ids, true)).active = HudProfiles.writable();
        this.screen.button(0, 2, 3, text("export.clipboard"), () -> this.write(ids, false));
    }

    private void write(List<String> ids, boolean file) {
        String json;
        try {
            json = HudProfiles.exportJson(this.profile.id(), this.selected.size() == ids.size() ? null : this.selected, this.includeMultiplier);
        } catch (IllegalArgumentException exception) {
            this.screen.notice(text("export.dependency"));
            return;
        }
        if (!file) {
            Minecraft.getInstance().keyboardHandler.setClipboard(json);
            this.screen.notice(text("export.copied"));
        } else if (HudProfiles.exportFile(json, false)) {
            this.exported();
        } else {
            this.screen.confirm(text("export.file"), text("export.overwrite"), () -> {
                HudProfiles.exportFile(json, true);
                this.exported();
            });
        }
    }

    private void exported() {
        this.screen.home(this.profile.id());
        this.screen.notice(text("export.saved"));
    }

    void importSource() {
        this.screen.open(() -> {
            this.screen.form(3);
            this.screen.header(text("import"), text("import.hint"));
            this.screen.button(2, 0, 1, text("import.file"), () -> this.read(true));
            this.screen.button(1, 0, 1, text("import.clipboard"), () -> this.read(false));
            this.screen.button(0, 0, 1, CommonComponents.GUI_BACK, this.screen::onClose);
        });
    }

    private void read(boolean file) {
        Preview preview;
        try {
            String json = file ? HudProfiles.importFile() : Minecraft.getInstance().keyboardHandler.getClipboard();
            preview = HudProfiles.preview(json, this.profile.id());
        } catch (IllegalArgumentException exception) {
            this.screen.notice(text("import.invalid"));
            return;
        }
        this.mode = Mode.NEW;
        this.removeMissing = false;
        this.screen.open(() -> this.preview(preview));
    }

    private static Component modeLabel(Mode mode) {
        return text("mode." + mode.name().toLowerCase(Locale.ROOT));
    }

    private void preview(Preview preview) {
        boolean hasMissing = !preview.missing().isEmpty();
        int modeRow = hasMissing ? 2 : 1;
        HudProfileList list = this.screen.list(modeRow + 1);
        this.screen.button(0, 0, 2, CommonComponents.GUI_CANCEL, this.screen::onClose);
        Button apply = this.screen.button(0, 1, 2, modeLabel(this.mode), () -> this.confirm(preview));
        this.screen.cycle(modeRow, text("import.mode"), CycleButton.<Mode>builder(HudProfileShare::modeLabel)
                .withValues(Mode.values()).withInitialValue(this.mode), mode -> {
            this.mode = mode;
            this.updatePreview(preview, list, apply);
        });
        if (hasMissing) {
            this.screen.cycle(1, text("import.remove"), CycleButton.onOffBuilder(this.removeMissing), remove -> {
                this.removeMissing = remove;
                this.updatePreview(preview, list, apply);
            });
        }
        this.updatePreview(preview, list, apply);
    }

    private void updatePreview(Preview preview, HudProfileList list, Button apply) {
        list.clearRows();
        apply.setMessage(modeLabel(this.mode));
        HudLayout retained;
        try {
            retained = preview.retained(this.removeMissing);
        } catch (IllegalArgumentException exception) {
            this.screen.header(text("import.title", preview.name()), text("import.cannot_remove"));
            apply.active = false;
            return;
        }
        boolean full = this.mode == Mode.NEW && HudProfiles.all().size() >= HudProfiles.MAX_PROFILES;
        apply.active = !full;
        Set<String> incoming = HudLayoutJson.ids(retained);
        Set<String> explicit = HudLayoutJson.explicitIds(retained);
        Set<String> target = this.mode == Mode.NEW ? Set.of() : HudLayoutJson.explicitIds(this.profile.layout());
        Set<String> cleared = new HashSet<>();
        Set<String> indirect = Set.of();
        if (this.mode == Mode.MERGE) {
            try {
                HudLayout merged = HudLayoutJson.merge(this.profile.layout(), retained);
                indirect = this.indirectChanges(merged, target, explicit);
            } catch (IllegalArgumentException exception) {
                this.screen.header(text("import.title", preview.name()), text("invalid"));
                apply.active = false;
                return;
            }
        } else if (this.mode == Mode.REPLACE) {
            cleared.addAll(target);
            cleared.removeAll(explicit);
        }
        int missing = this.removeMissing ? 0 : preview.missing().size();
        var counts = text("import.counts", incoming.size() - missing, missing);
        Component settings = this.settings(preview);
        if (this.mode != Mode.NEW) {
            long overwritten = explicit.stream().filter(target::contains).count();
            counts.append(text("import.overwrites", overwritten));
            if (this.mode == Mode.REPLACE) {
                counts.append(text("import.clears", cleared.size()));
                this.warning = text("replace", name(this.profile), overwritten, cleared.size(), settings);
            } else {
                if (!indirect.isEmpty()) {
                    counts.append(text("import.affected", indirect.size()));
                }
                this.warning = text("merge", name(this.profile), overwritten, indirect.size(), settings);
            }
            list.add(text("import.target", name(this.profile)));
        }
        this.screen.header(text("import.title", preview.name()), full ? text("import.full", HudProfiles.MAX_PROFILES) : counts);
        if (full) {
            list.add(counts);
        }
        list.add(settings);
        Set<String> rows = new TreeSet<>(incoming);
        rows.addAll(cleared);
        rows.addAll(indirect);
        for (String id : rows) {
            Component label = element(id);
            if (incoming.contains(id) && preview.missing().contains(id)) {
                label = text("import.missing", label).withStyle(ChatFormatting.YELLOW);
            }
            if (cleared.contains(id)) {
                label = text("import.clear", label).withStyle(ChatFormatting.GOLD);
            } else if (indirect.contains(id)) {
                label = text("import.indirect", label).withStyle(ChatFormatting.GOLD);
            } else if (!explicit.contains(id)) {
                label = text("import.reference", label);
            } else if (target.contains(id)) {
                label = text("import.conflict", label).withStyle(ChatFormatting.GOLD);
            } else {
                label = text("import.valid", label);
            }
            list.add(label, Component.literal(id));
        }
    }

    private Set<String> indirectChanges(HudLayout merged, Set<String> target, Set<String> explicit) {
        HudLayout before = this.profile.layout();
        Set<String> after = HudLayoutJson.explicitIds(merged);
        Set<String> changes = new HashSet<>(target);
        changes.addAll(after);
        changes.removeAll(explicit);
        changes.removeIf(id -> target.contains(id) == after.contains(id)
                && before.rule(id).equals(merged.rule(id))
                && before.detached(id) == merged.detached(id)
                && before.explicitlyHidden(id) == merged.explicitlyHidden(id));
        return changes;
    }

    private Component settings(Preview preview) {
        Component multiplier;
        if (this.mode == Mode.NEW) {
            multiplier = scale(preview.multiplier() == null ? HudProfile.DEFAULT_MULTIPLIER : preview.multiplier());
        } else if (preview.multiplier() == null) {
            multiplier = text("import.keep_scale");
        } else if (preview.multiplier() == this.profile.multiplier()) {
            multiplier = scale(preview.multiplier());
        } else {
            multiplier = scale(this.profile.multiplier()).copy().append(" → ").append(scale(preview.multiplier()));
        }
        return this.mode == Mode.MERGE ? text("import.merge_settings", multiplier)
                : text("import.settings", CommonComponents.optionStatus(preview.layout().snapping()), multiplier);
    }

    private void confirm(Preview preview) {
        if (this.mode == Mode.NEW) {
            this.apply(preview);
            return;
        }
        this.screen.confirm(modeLabel(this.mode), this.warning, () -> {
            if (preview.multiplier() == null) {
                this.apply(preview);
            } else {
                this.screen.guard(this.profile, preview.multiplier(), () -> this.apply(preview));
            }
        });
    }

    private void apply(Preview preview) {
        HudProfile result = HudProfiles.apply(preview, this.profile.id(), this.mode, this.removeMissing);
        this.screen.changed(result.id(), this.mode != Mode.NEW && preview.multiplier() != null);
    }
}
