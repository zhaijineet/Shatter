package net.zhaiji.shatter.client.screen;

import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.client.hud.HudProfile;
import net.zhaiji.shatter.client.hud.HudProfiles;
import net.zhaiji.shatter.client.key.KeyMappings;

import static net.zhaiji.shatter.client.screen.HudProfilesScreen.name;
import static net.zhaiji.shatter.client.screen.HudProfilesScreen.text;

final class HudProfileSlots {
    private final HudProfilesScreen screen;
    private final HudProfile profile;
    private final int current;
    private int selection;

    HudProfileSlots(HudProfilesScreen screen, HudProfile profile) {
        this.screen = screen;
        this.profile = profile;
        this.current = HudProfiles.slot(profile.id());
        this.selection = this.current;
    }

    void show() {
        HudProfileList list = this.screen.list(1);
        var profiles = HudProfiles.all();
        for (int index = 1; index <= HudProfiles.SLOT_COUNT; index++) {
            int slot = index % HudProfiles.SLOT_COUNT;
            String id = HudProfiles.slotId(slot);
            if (this.selection < 0 && id == null) {
                this.selection = slot;
            }
            Component occupant = profiles.stream().filter(candidate -> candidate.id().equals(id))
                    .findFirst().map(HudProfilesScreen::name).orElseGet(() -> text("slot.empty"));
            Component key = KeyMappings.PROFILE_SLOTS.get(slot).getTranslatedKeyMessage();
            list.add(text("slot.row", slot, occupant), text("slot.keys"), key);
        }
        this.screen.button(0, 0, 3, CommonComponents.GUI_CANCEL, this.screen::onClose);
        this.screen.button(0, 1, 3, text("slot.clear"), () -> this.assign(-1)).active = this.current >= 0;
        Button apply = this.screen.button(0, 2, 3, text("slot.assign"), () -> this.assign(this.selection));
        list.onDoubleClick(() -> HudProfiles.slotId(this.selection) == null ? apply : null);
        list.onSelect(this.selection == 0 ? HudProfiles.SLOT_COUNT - 1 : this.selection - 1, index -> {
            this.selection = (index + 1) % HudProfiles.SLOT_COUNT;
            boolean occupied = this.selection != this.current && HudProfiles.slotId(this.selection) != null;
            String action = !occupied ? "slot.assign" : this.current < 0 ? "slot.replace" : "slot.swap";
            apply.setMessage(text(action));
            apply.active = this.selection != this.current;
            Component hint = !occupied ? text("slot.keys") : this.current < 0 ? text("slot.replace_hint", this.selection)
                    : text("slot.swap_hint", this.selection, this.current);
            this.screen.header(text("slot.title", name(this.profile)), hint);
        });
    }

    private void assign(int slot) {
        HudProfiles.assignSlot(this.profile.id(), slot);
        this.screen.onClose();
    }
}
