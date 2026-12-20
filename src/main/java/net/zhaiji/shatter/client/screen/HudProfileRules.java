package net.zhaiji.shatter.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.zhaiji.shatter.client.hud.HudConditions.Rule;
import net.zhaiji.shatter.client.hud.HudConditions.Type;
import net.zhaiji.shatter.client.hud.HudProfile;
import net.zhaiji.shatter.client.hud.HudProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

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
        boolean paused = HudProfiles.pinnedId() != null && HudProfiles.hasEnabledRules();
        this.screen.header(text("rules"), text(paused ? "paused" : "order"));
        HudProfileList list = this.screen.list(3);
        if (rules.isEmpty()) {
            list.add(text("no_rules"));
        }
        for (int position = 0; position < rules.size(); position++) {
            list.add(text("priority", position + 1, this.summary(rules.get(position))));
        }
        var add = this.screen.button(2, 0, 3, text("add"), () -> this.screen.open(new Editor(rules.size(),
                new Rule(this.selected.id(), Type.SURVIVAL, "", true))::show));
        add.active = rules.size() < HudProfiles.MAX_RULES;
        if (!add.active) {
            add.setTooltip(Tooltip.create(text("rules_full", HudProfiles.MAX_RULES)));
        }
        this.screen.button(2, 1, 3, text("edit"), () -> this.screen.open(new Editor(this.index, rules.get(this.index))::show)).active = !rules.isEmpty();
        this.screen.button(2, 2, 3, text("toggle"), this::toggle).active = !rules.isEmpty();
        var up = this.screen.button(1, 0, 3, text("up"), () -> this.move(-1));
        var down = this.screen.button(1, 1, 3, text("down"), () -> this.move(1));
        this.screen.button(1, 2, 3, text("remove"), () -> this.screen.confirm(text("remove"),
                this.summary(rules.get(this.index)), this::remove)).active = !rules.isEmpty();
        this.screen.button(0, 0, 2, text("debounce", seconds()), this::debounce);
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
        Component condition = rule.type() == Type.DIMENSION ? dimensionLabel(rule.dimension()) : condition(rule.type());
        return text("rule", CommonComponents.optionStatus(rule.enabled()), condition, name(this.target(rule)));
    }

    private static String seconds() {
        return BigDecimal.valueOf(HudProfiles.debounce() * 5L, 2).stripTrailingZeros().toPlainString();
    }

    private void debounce() {
        this.screen.prompt(text("rules"), text("delay"), text("delay_hint"), seconds(), 8, value -> {
            if (!value.matches("[0-9]+(?:[.,][0-9]*)?")) {
                this.screen.notice(text("delay_hint"));
                return;
            }
            BigDecimal ticks = new BigDecimal(value.replace(',', '.')).multiply(BigDecimal.valueOf(20)).stripTrailingZeros();
            if (ticks.scale() > 0 || ticks.compareTo(BigDecimal.valueOf(200)) > 0) {
                this.screen.notice(text("delay_hint"));
                return;
            }
            HudProfiles.setRules(HudProfiles.rules(), ticks.intValueExact());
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
        updated.set(this.index, new Rule(previous.profileId(), previous.type(), previous.dimension(), !previous.enabled()));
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

    private static Component dimensionLabel(String dimension) {
        return switch (dimension) {
            case "minecraft:overworld" -> text("dimension.overworld");
            case "minecraft:the_nether" -> text("dimension.nether");
            case "minecraft:the_end" -> text("dimension.end");
            default -> Component.literal(dimension);
        };
    }

    private <T> void choose(Component title, List<T> options, T initial, Function<T, Component> label, Consumer<T> accept) {
        class Picker {
            private int selection = Math.max(0, options.indexOf(initial));

            void show() {
                screen.header(title, text("choose"));
                HudProfileList list = screen.list(1);
                options.forEach(option -> list.add(label.apply(option)));
                list.onSelect(this.selection, index -> this.selection = index);
                screen.button(0, 0, 2, CommonComponents.GUI_CANCEL, screen::onClose);
                screen.button(0, 1, 2, CommonComponents.GUI_DONE, () -> {
                    accept.accept(options.get(this.selection));
                    screen.onClose();
                });
            }
        }
        this.screen.open(new Picker()::show);
    }

    private final class Editor {
        private final int position;
        private HudProfile profile;
        private Type type;
        private String dimension;
        private boolean enabled;

        Editor(int position, Rule initial) {
            this.position = position;
            this.profile = target(initial);
            this.type = initial.type();
            var level = Minecraft.getInstance().level;
            this.dimension = initial.dimension().isEmpty() ? (level == null ? Level.OVERWORLD : level.dimension()).location().toString() : initial.dimension();
            this.enabled = initial.enabled();
        }

        void show() {
            boolean dimensionCondition = this.type == Type.DIMENSION;
            screen.header(text(this.position < HudProfiles.rules().size() ? "edit" : "add"),
                    dimensionCondition ? text("dimension_hint") : Component.empty());
            int row = dimensionCondition ? 3 : 2;
            screen.form(row + 1);
            screen.button(row, 0, 2, CommonComponents.optionNameValue(text("condition"), condition(this.type)),
                    () -> choose(text("condition"), List.of(Type.values()), this.type, HudProfileRules::condition, type -> this.type = type));
            screen.button(row, 1, 2, CommonComponents.optionNameValue(text("target"), name(this.profile)),
                    () -> choose(text("target"), HudProfiles.all(), this.profile, HudProfilesScreen::name, profile -> this.profile = profile));
            if (dimensionCondition) {
                screen.button(2, 0, 3, text("dimensions"), this::chooseDimension);
                screen.inputField(2, text("dimension"), this.dimension, 256, value -> this.dimension = value);
            }
            screen.cycle(1, text("enabled"), CycleButton.onOffBuilder(this.enabled), value -> this.enabled = value);
            screen.button(0, 0, 2, CommonComponents.GUI_CANCEL, screen::onClose);
            screen.submitOnEnter(screen.button(0, 1, 2, text("save"), this::save));
        }

        private void chooseDimension() {
            var connection = Minecraft.getInstance().getConnection();
            var levels = connection == null || connection.levels().isEmpty()
                    ? List.of(Level.OVERWORLD, Level.NETHER, Level.END) : connection.levels();
            List<String> options = levels.stream().map(level -> level.location().toString()).sorted().toList();
            choose(text("dimensions"), options, this.dimension, HudProfileRules::dimensionLabel, value -> this.dimension = value);
        }

        private void save() {
            List<Rule> updated = new ArrayList<>(HudProfiles.rules());
            Rule rule = new Rule(this.profile.id(), this.type, this.type == Type.DIMENSION ? this.dimension.strip() : "", this.enabled);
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
