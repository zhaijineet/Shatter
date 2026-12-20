package net.zhaiji.shatter.client.screen;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.client.hud.HudConditions.Rule;
import net.zhaiji.shatter.client.hud.HudConditions.Type;
import net.zhaiji.shatter.client.hud.HudProfile;
import net.zhaiji.shatter.client.hud.HudProfiles;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static net.zhaiji.shatter.client.screen.HudProfilesScreen.name;
import static net.zhaiji.shatter.client.screen.HudProfilesScreen.text;

final class HudProfileRules {
    private final HudProfilesScreen screen;
    private final HudProfile selected;
    private int index;

    HudProfileRules(HudProfilesScreen screen, HudProfile selected) {
        this.screen = screen;
        this.selected = selected;
    }

    void show() {
        List<Rule> rules = HudProfiles.rules();
        this.screen.header(text("rules"), text(HudProfiles.pinnedId() == null ? "order" : "paused"));
        HudProfileList list = this.screen.list(3);
        if (rules.isEmpty()) {
            list.add(text("no_rules"));
        }
        for (Rule rule : rules) {
            list.add(this.summary(rule));
        }
        this.screen.button(2, 0, 3, text("add"), () -> this.screen.open(new Editor(rules.size(),
                new Rule(this.selected.id(), Type.SURVIVAL, "", 0, true))::show)).active = rules.size() < 128;
        this.screen.button(2, 1, 3, text("edit"), () -> this.screen.open(new Editor(this.index, rules.get(this.index))::show)).active = !rules.isEmpty();
        this.screen.button(2, 2, 3, text("toggle"), this::toggle).active = !rules.isEmpty();
        Button up = this.screen.button(1, 0, 3, text("up"), () -> this.move(-1));
        Button down = this.screen.button(1, 1, 3, text("down"), () -> this.move(1));
        this.screen.button(1, 2, 3, text("remove"), () -> this.screen.confirm(text("remove"),
                this.summary(rules.get(this.index)), this::remove)).active = !rules.isEmpty();
        this.screen.button(0, 0, 2, text("debounce", HudProfiles.debounce()), this::debounce);
        this.screen.button(0, 1, 2, CommonComponents.GUI_BACK, this.screen::onClose);
        list.onSelect(this.index, index -> {
            this.index = index;
            up.active = index > 0;
            down.active = index + 1 < rules.size();
        });
    }

    private HudProfile target(Rule rule) {
        return HudProfiles.all().stream().filter(profile -> profile.id().equals(rule.profileId())).findFirst().orElseThrow();
    }

    private static Component condition(Type type) {
        return text("condition." + type.name().toLowerCase(Locale.ROOT));
    }

    private Component summary(Rule rule) {
        Component condition = rule.type() == Type.DIMENSION ? Component.literal(rule.dimension()) : condition(rule.type());
        return text("rule", CommonComponents.optionStatus(rule.enabled()), rule.priority(), condition, name(this.target(rule)));
    }

    private void debounce() {
        this.screen.prompt(text("rules"), text("delay"), text("delay_hint"), Integer.toString(HudProfiles.debounce()), 3, value -> {
            HudProfiles.setRules(HudProfiles.rules(), Integer.parseInt(value));
            this.screen.onClose();
        });
    }

    private void remove() {
        List<Rule> updated = new ArrayList<>(HudProfiles.rules());
        updated.remove(this.index);
        HudProfiles.setRules(updated, HudProfiles.debounce());
        this.screen.onClose();
    }

    private void toggle() {
        List<Rule> updated = new ArrayList<>(HudProfiles.rules());
        Rule previous = updated.get(this.index);
        updated.set(this.index, new Rule(previous.profileId(), previous.type(), previous.dimension(), previous.priority(), !previous.enabled()));
        HudProfiles.setRules(updated, HudProfiles.debounce());
        this.screen.refresh();
    }

    private void move(int offset) {
        List<Rule> updated = new ArrayList<>(HudProfiles.rules());
        Collections.swap(updated, this.index, this.index + offset);
        HudProfiles.setRules(updated, HudProfiles.debounce());
        this.index += offset;
        this.screen.refresh();
    }

    private final class Editor {
        private final int position;
        private HudProfile profile;
        private Type type;
        private String dimension;
        private String priority;
        private boolean enabled;
        private EditBox dimensionInput;

        Editor(int position, Rule initial) {
            this.position = position;
            this.profile = target(initial);
            this.type = initial.type();
            this.dimension = initial.dimension().isEmpty() ? "minecraft:overworld" : initial.dimension();
            this.priority = Integer.toString(initial.priority());
            this.enabled = initial.enabled();
        }

        void show() {
            screen.header(text(this.position < HudProfiles.rules().size() ? "edit" : "add"), text("rule_hint"));
            screen.cycle(5, text("target"), CycleButton.builder(HudProfilesScreen::name)
                    .withValues(HudProfiles.all()).withInitialValue(this.profile), value -> this.profile = value);
            screen.cycle(4, text("condition"), CycleButton.builder(HudProfileRules::condition)
                    .withValues(Type.values()).withInitialValue(this.type), value -> {
                this.type = value;
                this.dimensionInput.active = value == Type.DIMENSION;
            });
            this.dimensionInput = screen.input(3, text("dimension"), this.dimension, 256, value -> this.dimension = value);
            this.dimensionInput.active = this.type == Type.DIMENSION;
            screen.input(2, text("priority"), this.priority, 4, value -> this.priority = value);
            screen.cycle(1, text("enabled"), CycleButton.onOffBuilder(this.enabled), value -> this.enabled = value);
            screen.button(0, 0, 2, CommonComponents.GUI_CANCEL, screen::onClose);
            screen.button(0, 1, 2, text("save"), this::save);
        }

        private void save() {
            List<Rule> updated = new ArrayList<>(HudProfiles.rules());
            Rule rule = new Rule(this.profile.id(), this.type, this.type == Type.DIMENSION ? this.dimension.strip() : "",
                    Integer.parseInt(this.priority), this.enabled);
            if (this.position == updated.size()) {
                updated.add(rule);
            } else {
                updated.set(this.position, rule);
            }
            HudProfiles.setRules(updated, HudProfiles.debounce());
            index = this.position;
            screen.onClose();
        }
    }
}
