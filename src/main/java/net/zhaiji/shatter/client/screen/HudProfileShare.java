package net.zhaiji.shatter.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.client.hud.HudLayoutJson;
import net.zhaiji.shatter.client.hud.HudProfile;
import net.zhaiji.shatter.client.hud.HudProfiles;
import net.zhaiji.shatter.client.hud.HudProfiles.Mode;
import net.zhaiji.shatter.client.hud.HudProfiles.Preview;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static net.zhaiji.shatter.client.screen.HudProfilesScreen.name;
import static net.zhaiji.shatter.client.screen.HudProfilesScreen.scale;
import static net.zhaiji.shatter.client.screen.HudProfilesScreen.text;

final class HudProfileShare {
    private final HudProfilesScreen screen;
    private final HudProfile profile;
    private final Set<String> selected = new HashSet<>();
    private boolean includeMultiplier;
    private Mode mode;
    private boolean removeMissing;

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
            missing.stream().sorted().forEach(id -> list.add(Component.literal(id)));
            this.screen.button(0, 0, 2, CommonComponents.GUI_CANCEL, this.screen::onClose);
            this.screen.button(0, 1, 2, text("clean"), () -> this.screen.confirm(text("clean"),
                    text("clean.confirm", name(this.profile), missing.size()), () -> {
                        HudProfiles.clean(this.profile.id());
                        this.screen.changed(this.profile.id());
                    }));
        });
    }

    void export() {
        List<String> ids = HudProfiles.ids(this.profile.id()).stream().sorted().toList();
        this.selected.addAll(ids);
        this.screen.open(() -> this.exportOptions(ids));
    }

    private void exportOptions(List<String> ids) {
        this.screen.header(text("export.title", name(this.profile)), text("export.hint"));
        HudProfileList list = this.screen.list(4);
        for (String id : ids) {
            list.add(this.choice(id));
        }
        if (ids.isEmpty()) {
            list.add(text("export.empty"));
        } else {
            list.onToggle(index -> {
                String id = ids.get(index);
                if (!this.selected.remove(id)) {
                    this.selected.add(id);
                }
                list.label(index, this.choice(id));
            });
        }
        this.screen.button(3, 0, 2, text("export.all"), () -> {
            this.selected.addAll(ids);
            this.screen.refresh();
        }).active = !ids.isEmpty();
        this.screen.button(3, 1, 2, text("export.none"), () -> {
            this.selected.clear();
            this.screen.refresh();
        }).active = !ids.isEmpty();
        this.screen.cycle(2, text("export.scale", scale(this.profile.multiplier())), CycleButton.onOffBuilder(this.includeMultiplier),
                value -> this.includeMultiplier = value).active = this.profile.multiplier() != null;
        this.screen.button(1, 0, 2, text("export.file"), () -> this.write(ids, true)).active = HudProfiles.writable();
        this.screen.button(1, 1, 2, text("export.clipboard"), () -> this.write(ids, false));
        this.screen.button(0, 0, 1, CommonComponents.GUI_BACK, this.screen::onClose);
    }

    private Component choice(String id) {
        return this.selected.contains(id) ? text("export.selected", id).withStyle(ChatFormatting.GREEN) : text("export.skip", id);
    }

    private void write(List<String> ids, boolean file) {
        String json;
        try {
            json = HudProfiles.exportJson(this.profile.id(), this.selected.size() == ids.size() ? null : this.selected, this.includeMultiplier);
        } catch (IllegalArgumentException exception) {
            this.screen.notice(text("export.dependency"));
            return;
        }
        if (file) {
            this.screen.confirm(text("export.file"), text("export.overwrite"), () -> {
                HudProfiles.exportFile(json);
                this.screen.home(this.profile.id());
                this.screen.notice(text("export.saved"));
            });
        } else {
            Minecraft.getInstance().keyboardHandler.setClipboard(json);
            this.screen.home(this.profile.id());
            this.screen.notice(text("export.copied"));
        }
    }

    void importSource() {
        this.screen.open(() -> {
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

    private void preview(Preview preview) {
        this.screen.header(text("import.title", preview.name()), text("import.counts", preview.valid().size(),
                preview.missing().size(), preview.conflicts().size()));
        HudProfileList list = this.screen.list(3);
        list.add(text("import.settings", CommonComponents.optionStatus(preview.layout().snapping()), scale(preview.multiplier())));
        list.add(text("import.target", name(this.profile)));
        preview.conflicts().stream().sorted().forEach(id -> list.add(text("import.conflict", id).withStyle(ChatFormatting.GOLD)));
        preview.missing().stream().sorted().forEach(id -> list.add(text("import.missing", id).withStyle(ChatFormatting.YELLOW)));
        preview.valid().stream().sorted().forEach(id -> list.add(text("import.valid", id)));
        this.screen.cycle(2, text("import.mode"), CycleButton.<Mode>builder(mode -> text("mode." + mode.name().toLowerCase(Locale.ROOT)))
                .withValues(Mode.values()).withInitialValue(this.mode), mode -> this.mode = mode);
        this.screen.cycle(1, text("import.remove"), CycleButton.onOffBuilder(this.removeMissing),
                value -> this.removeMissing = value).active = !preview.missing().isEmpty();
        this.screen.button(0, 0, 2, CommonComponents.GUI_CANCEL, this.screen::onClose);
        this.screen.button(0, 1, 2, text("apply"), () -> {
            if (this.mode == Mode.NEW) {
                this.apply(preview);
            } else {
                Component warning = this.mode == Mode.MERGE ? text("merge", name(this.profile), conflicts(preview, this.removeMissing))
                        : text("replace", name(this.profile));
                this.screen.confirm(text("apply"), warning, () -> this.apply(preview));
            }
        });
    }

    private static long conflicts(Preview preview, boolean removeMissing) {
        if (!removeMissing || preview.missing().isEmpty()) {
            return preview.conflicts().size();
        }
        Set<String> retained = HudLayoutJson.explicitIds(preview.retained(true));
        return preview.conflicts().stream().filter(retained::contains).count();
    }

    private void apply(Preview preview) {
        HudProfile result = HudProfiles.apply(preview, this.profile.id(), this.mode, this.removeMissing);
        this.screen.changed(result.id());
    }
}
