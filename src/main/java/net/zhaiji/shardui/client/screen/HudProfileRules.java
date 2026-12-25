package net.zhaiji.shardui.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.zhaiji.shardui.client.hud.HudConditions;
import net.zhaiji.shardui.client.hud.HudConditions.Rule;
import net.zhaiji.shardui.client.hud.HudConditions.Type;
import net.zhaiji.shardui.client.hud.HudProfile;
import net.zhaiji.shardui.client.hud.HudProfiles;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static net.zhaiji.shardui.client.screen.HudProfilesScreen.name;
import static net.zhaiji.shardui.client.screen.HudProfilesScreen.text;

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
        Rule matched = HudProfiles.matchedRule();
        this.screen.header(matched == null ? text("rules_fallback", name(HudProfiles.get(HudProfiles.defaultId()))) : text("rules"),
                text(rules.isEmpty() ? "no_rules" : "order"));
        Runnable create = () -> this.screen.open(new Editor(rules.size(), new Rule(this.selected.id(), Type.SURVIVAL, "", true))::show);
        if (rules.isEmpty()) {
            this.screen.form(2);
            this.screen.button(1, 0, 1, text("add"), create);
        } else {
            this.showRules(rules, matched == null ? -1 : rules.indexOf(matched), create);
        }
        this.screen.button(0, 0, 2, HudProfiles.debounce() == 0 ? text("no_delay") : text("debounce", seconds()), this::debounce);
        this.screen.button(0, 1, 2, CommonComponents.GUI_BACK, this.screen::onClose);
    }

    private void showRules(List<Rule> rules, int match, Runnable create) {
        HudProfileList list = this.screen.list(3);
        Map<String, Component> dimensions = rules.stream().anyMatch(rule -> rule.type() == Type.DIMENSION) ? dimensions("") : Map.of();
        for (int position = 0; position < rules.size(); position++) {
            Rule rule = rules.get(position);
            list.add(text("priority", position + 1, summary(rule, dimensions)),
                    rule.type() == Type.DIMENSION ? Component.literal(rule.dimension()) : null, position == match ? text("rule_match") : null);
        }
        var add = this.screen.button(2, 0, 3, text("add"), create);
        add.active = rules.size() < HudProfiles.MAX_RULES;
        if (!add.active) {
            add.setTooltip(Tooltip.create(text("rules_full", HudProfiles.MAX_RULES)));
        }
        var edit = this.screen.button(2, 1, 3, text("edit"), () -> this.screen.open(new Editor(this.index, rules.get(this.index))::show));
        list.onDoubleClick(() -> edit);
        var toggle = this.screen.button(2, 2, 3, Component.empty(), this::toggle);
        toggle.setTooltip(Tooltip.create(text("toggle_hint")));
        var up = this.screen.button(1, 0, 3, text("up"), () -> this.move(-1));
        var down = this.screen.button(1, 1, 3, text("down"), () -> this.move(1));
        this.screen.button(1, 2, 3, text("remove"), () -> this.screen.confirm(text("remove"),
                summary(rules.get(this.index), dimensions), this::remove));
        list.onSelect(this.index, index -> {
            this.index = index;
            up.active = index > 0;
            down.active = index + 1 < rules.size();
            toggle.setMessage(text(rules.get(index).enabled() ? "rule_enabled" : "rule_disabled"));
        });
    }

    static Component condition(Rule rule) {
        return rule.type() == Type.DIMENSION ? dimensions(rule.dimension()).get(rule.dimension()) : condition(rule.type());
    }

    private static Component condition(Type type) {
        return text("condition." + type.name().toLowerCase(Locale.ROOT));
    }

    private static Component summary(Rule rule, Map<String, Component> dimensions) {
        Component condition = rule.type() == Type.DIMENSION ? dimensions.get(rule.dimension()) : condition(rule.type());
        return text("rule", CommonComponents.optionStatus(rule.enabled()), condition, name(HudProfiles.get(rule.profileId())));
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

    private static Map<String, Component> dimensions(String selection) {
        var connection = Minecraft.getInstance().getConnection();
        var levels = connection == null || connection.levels().isEmpty()
                ? List.of(Level.OVERWORLD, Level.NETHER, Level.END) : connection.levels();
        Set<String> available = levels.stream().map(level -> level.identifier().toString()).collect(Collectors.toSet());
        List<String> retained = new ArrayList<>();
        for (Rule rule : HudProfiles.rules()) {
            if (rule.type() == Type.DIMENSION) {
                retained.add(rule.dimension());
            }
        }
        if (!selection.isEmpty()) {
            retained.add(selection);
        }
        return HudNames.dimensions(available, retained);
    }

    private <T> void choose(Component title, List<T> options, T initial, BiConsumer<HudProfileList, T> add,
                            Consumer<T> accept, @Nullable Consumer<T> manual) {
        class Picker {
            private int selection = Math.max(0, options.indexOf(initial));

            void show() {
                screen.header(title, text("choose"));
                HudProfileList list = screen.list(1);
                options.forEach(option -> add.accept(list, option));
                list.onSelect(this.selection, index -> this.selection = index);
                int columns = manual == null ? 2 : 3;
                screen.button(0, 0, columns, CommonComponents.GUI_CANCEL, screen::onClose);
                if (manual != null) {
                    screen.button(0, 1, columns, text("dimension_manual"), () -> manual.accept(options.get(this.selection)));
                }
                var done = screen.button(0, columns - 1, columns, CommonComponents.GUI_DONE, () -> {
                    accept.accept(options.get(this.selection));
                    screen.onClose();
                });
                list.onDoubleClick(() -> done);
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
            this.profile = HudProfiles.get(initial.profileId());
            this.type = initial.type();
            var level = Minecraft.getInstance().level;
            this.dimension = initial.dimension().isEmpty() ? (level == null ? Level.OVERWORLD : level.dimension()).identifier().toString() : initial.dimension();
            this.enabled = initial.enabled();
        }

        void show() {
            boolean dimensionCondition = this.type == Type.DIMENSION;
            screen.header(text(this.position < HudProfiles.rules().size() ? "edit" : "add"), Component.empty());
            int row = dimensionCondition ? 3 : 2;
            screen.form(row + 1);
            screen.button(row, 0, 2, CommonComponents.optionNameValue(text("condition"), condition(this.type)),
                    () -> choose(text("condition"), List.of(Type.values()), this.type,
                            (list, type) -> list.add(condition(type)), type -> this.type = type, null));
            List<HudProfile> profiles = HudProfiles.all();
            screen.button(row, 1, 2, CommonComponents.optionNameValue(text("target"), name(this.profile)),
                    () -> choose(text("target"), profiles, this.profile,
                            (list, profile) -> list.add(name(profile)), profile -> this.profile = profile, null))
                    .active = profiles.size() > 1;
            if (dimensionCondition) {
                Map<String, Component> names = dimensions(this.dimension);
                screen.button(2, 0, 1, CommonComponents.optionNameValue(text("dimensions"), names.get(this.dimension)),
                        () -> choose(text("dimensions"), List.copyOf(names.keySet()), this.dimension,
                                (list, id) -> list.add(names.get(id), Component.literal(id)), id -> this.dimension = id, this::enterDimension))
                        .setTooltip(Tooltip.create(Component.literal(this.dimension)));
            }
            screen.cycle(1, text("enabled"), CycleButton.onOffBuilder(this.enabled), value -> this.enabled = value);
            screen.button(0, 0, 2, CommonComponents.GUI_CANCEL, screen::onClose);
            screen.button(0, 1, 2, text("save"), this::save);
        }

        private void enterDimension(String initial) {
            screen.prompt(text("dimension_manual"), text("dimension"), text("dimension_hint"), initial, 257, value -> {
                if (!HudConditions.validDimension(value)) {
                    screen.notice(text("dimension_hint"));
                    return;
                }
                this.dimension = value;
                screen.onClose();
                screen.onClose();
            });
        }

        private void save() {
            List<Rule> updated = new ArrayList<>(HudProfiles.rules());
            Rule rule = new Rule(this.profile.id(), this.type, this.type == Type.DIMENSION ? this.dimension : "", this.enabled);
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
