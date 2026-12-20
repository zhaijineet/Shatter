package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.zhaiji.shatter.client.hud.HudProfile;
import net.zhaiji.shatter.client.hud.HudProfiles;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

public final class HudProfilesScreen extends Screen {
    private final Screen parent;
    private final Runnable applied;
    private final Deque<Runnable> pages = new ArrayDeque<>();
    private HudProfile selected;
    private Component heading;
    private Component hint;
    private Component notice;
    private EditBox initialInput;
    private int actionKey = -1;
    private int stride;
    private int panelWidth;

    public HudProfilesScreen(Screen parent, Runnable applied) {
        super(text("title"));
        this.parent = parent;
        this.applied = applied;
        this.selected = HudProfiles.current();
        this.pages.push(this::profiles);
    }

    static MutableComponent text(String key, Object... arguments) {
        return Component.translatable("shatter.profiles." + key, arguments);
    }

    static Component name(HudProfile profile) {
        return text("name", profile.name(), profile.id().substring(0, Math.min(8, profile.id().length())));
    }

    static Component scale(@Nullable Double multiplier) {
        return multiplier == null ? text("inherit") : Component.literal(percent(multiplier) + "%");
    }

    private static String percent(double multiplier) {
        return BigDecimal.valueOf(multiplier).movePointRight(2).stripTrailingZeros().toPlainString();
    }

    @Override
    protected void init() {
        this.stride = Math.clamp((this.height - 80) / 4, 18, 24);
        this.panelWidth = Math.min(this.width - 12, 360);
        this.actionKey = -1;
        this.setDragging(false);
        this.initialInput = null;
        this.pages.getFirst().run();
    }

    @Override
    protected void setInitialFocus() {
        if (this.initialInput != null) {
            this.setInitialFocus(this.initialInput);
        } else {
            super.setInitialFocus();
        }
    }

    @Override
    public void setFocused(@Nullable GuiEventListener listener) {
        if (this.getFocused() != listener) {
            this.actionKey = -1;
            if (this.getFocused() instanceof HudProfileList list) {
                list.setFocused(null);
            }
        }
        super.setFocused(listener);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.actionKey != -1) {
            return true;
        }
        if (keyCode == InputConstants.KEY_ESCAPE || CommonInputs.selected(keyCode) && !(this.getFocused() instanceof EditBox)) {
            this.actionKey = keyCode;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (this.actionKey == keyCode && keyCode != -1) {
            this.actionKey = -1;
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public void tick() {
        if (!this.minecraft.isWindowActive()) {
            this.actionKey = -1;
            this.setDragging(false);
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return this.isDragging() && super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        if (this.pages.size() == 1) {
            this.minecraft.setScreen(this.parent);
        } else {
            this.pages.pop();
            this.refresh();
        }
    }

    void open(Runnable page) {
        this.pages.push(page);
        this.refresh();
    }

    void refresh() {
        this.notice = null;
        this.rebuildWidgets();
    }

    void home(String id) {
        this.selected = HudProfiles.all().stream().filter(profile -> profile.id().equals(id)).findFirst().orElse(HudProfiles.current());
        while (this.pages.size() > 1) {
            this.pages.pop();
        }
        this.refresh();
    }

    void changed(String id) {
        if (id.equals(HudProfiles.current().id()) || !HudProfiles.all().stream().anyMatch(profile -> profile.id().equals(id))) {
            this.applied.run();
        } else {
            this.home(id);
        }
    }

    void header(Component heading, Component hint) {
        this.heading = heading;
        this.hint = hint;
    }

    void notice(Component message) {
        this.notice = message;
        this.triggerImmediateNarration(true);
    }

    @Override
    public Component getNarrationMessage() {
        return this.heading == null ? this.title : CommonComponents.joinForNarration(this.heading, this.notice == null ? this.hint : this.notice);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        AbstractWidget.renderScrollingString(graphics, this.font, this.heading, 6, 1, this.width - 6, 18, 0xFFFFFF);
        AbstractWidget.renderScrollingString(graphics, this.font, this.notice == null ? this.hint : this.notice,
                6, 18, this.width - 6, 32, this.notice == null ? 0xCCCCCC : 0xFFFF80);
    }

    private int top(int row) {
        return this.height - 2 - (row + 1) * this.stride;
    }

    private int left(int column, int columns) {
        return (this.width - this.panelWidth) / 2 + (this.panelWidth + 4) * column / columns;
    }

    HudProfileList list(int footerRows) {
        return this.addRenderableWidget(new HudProfileList(this.minecraft, this.width, 36, this.top(footerRows - 1) - 42));
    }

    Button button(int row, int column, int columns, Component label, Runnable action) {
        int left = this.left(column, columns);
        int width = this.left(column + 1, columns) - left - 4;
        return this.addRenderableWidget(new Button(Button.builder(label, button -> {
            try {
                action.run();
            } catch (IllegalArgumentException exception) {
                this.notice(text("invalid"));
            } catch (IllegalStateException exception) {
                this.notice(text("failed"));
            }
        }).bounds(left, this.top(row), width, this.stride - 4)) {
            @Override
            public void onClick(double mouseX, double mouseY, int button) {
                // 翻页前先让原版容器完成按下时的焦点分发。
            }

            @Override
            public void onRelease(double mouseX, double mouseY) {
                if (this.isMouseOver(mouseX, mouseY)) {
                    this.onPress();
                }
            }
        });
    }

    <T> CycleButton<T> cycle(int row, Component label, CycleButton.Builder<T> builder, Consumer<T> change) {
        return this.addRenderableWidget(builder.create(this.left(0, 1), this.top(row), this.panelWidth, this.stride - 4,
                label, (button, value) -> change.accept(value)));
    }

    EditBox input(int row, Component label, String value, int length, Consumer<String> change) {
        int left = this.left(1, 3);
        int top = this.top(row);
        this.addRenderableOnly((graphics, mouseX, mouseY, partialTick) -> AbstractWidget.renderScrollingString(graphics, this.font,
                label, this.left(0, 1), top, left - 5, top + this.stride - 4, 0xFFFFFF));
        EditBox input = this.addRenderableWidget(new EditBox(this.font, left, top, this.left(1, 1) - left - 4, this.stride - 4, label));
        input.setMaxLength(length);
        input.setValue(value);
        input.setResponder(change);
        return input;
    }

    void prompt(Component heading, Component label, Component hint, String value, int length, Consumer<String> submit) {
        StringBuilder draft = new StringBuilder(value);
        this.open(() -> {
            this.header(heading, hint);
            this.initialInput = this.input(2, label, draft.toString(), length, input -> draft.replace(0, draft.length(), input));
            this.initialInput.setHighlightPos(0);
            this.button(0, 0, 2, CommonComponents.GUI_CANCEL, this::onClose);
            this.button(0, 1, 2, CommonComponents.GUI_DONE, () -> submit.accept(draft.toString().strip()));
        });
    }

    void confirm(Component heading, Component warning, Runnable accept) {
        this.open(() -> {
            this.header(heading, text("irreversible"));
            this.addRenderableOnly((graphics, mouseX, mouseY, partialTick) -> {
                int top = 36;
                for (var line : this.font.split(warning, this.panelWidth)) {
                    graphics.drawCenteredString(this.font, line, this.width / 2, top, 0xFFFFFF);
                    top += 11;
                }
            });
            this.button(0, 0, 2, CommonComponents.GUI_CANCEL, this::onClose);
            this.button(0, 1, 2, CommonComponents.GUI_YES, accept).setTooltip(Tooltip.create(warning));
        });
    }

    private void profiles() {
        List<HudProfile> profiles = HudProfiles.all();
        boolean writable = HudProfiles.writable();
        String pinned = HudProfiles.pinnedId();
        this.header(this.title, writable ? text(pinned == null ? "automatic" : "pinned", name(HudProfiles.current())) : text("readonly"));
        HudProfileList list = this.list(4);
        for (HudProfile profile : profiles) {
            MutableComponent label = name(profile).copy();
            if (profile.id().equals(HudProfiles.defaultId())) {
                label.append(text("fallback").withStyle(ChatFormatting.YELLOW));
            }
            label.append(text("multiplier", scale(profile.multiplier())).withStyle(ChatFormatting.GRAY));
            list.add(label);
        }
        Button pin = this.button(3, 0, 3, text("pin"), () -> this.select(this.selected.id()));
        this.button(3, 1, 3, text("auto"), () -> this.select(null)).active = writable && pinned != null;
        Button fallback = this.button(3, 2, 3, text("default"), () -> {
            String previous = HudProfiles.current().id();
            HudProfiles.setDefault(this.selected.id());
            if (!HudProfiles.current().id().equals(previous)) {
                this.applied.run();
            } else {
                this.refresh();
            }
        });
        this.button(2, 0, 4, text("new"), () -> this.editName("new")).active = writable && profiles.size() < 64;
        this.button(2, 1, 4, text("copy"), () -> this.editName("copy")).active = writable && profiles.size() < 64;
        this.button(2, 2, 4, text("rename"), () -> this.editName("rename")).active = writable;
        this.button(2, 3, 4, text("delete"), this::delete).active = writable && profiles.size() > 1;
        this.button(1, 0, 4, text("scale"), this::editScale).active = writable;
        this.button(1, 1, 4, text("clean"), () -> new HudProfileShare(this, this.selected).clean()).active = writable;
        this.button(1, 2, 4, text("export"), () -> new HudProfileShare(this, this.selected).export());
        this.button(1, 3, 4, text("import"), () -> new HudProfileShare(this, this.selected).importSource()).active = writable;
        this.button(0, 0, 2, text("rules"), () -> this.open(new HudProfileRules(this, this.selected)::show)).active = writable;
        this.button(0, 1, 2, CommonComponents.GUI_BACK, this::onClose);
        list.onSelect(profiles.indexOf(this.selected), index -> {
            this.selected = profiles.get(index);
            pin.active = writable && !this.selected.id().equals(pinned);
            fallback.active = writable && !this.selected.id().equals(HudProfiles.defaultId());
        });
    }

    private void select(@Nullable String id) {
        HudProfiles.select(id);
        this.applied.run();
    }

    private void editName(String operation) {
        String id = this.selected.id();
        this.prompt(text(operation), text("label"), text("name_hint"), operation.equals("new") ? "" : this.selected.name(), 32, name -> {
            if (name.isBlank()) {
                this.notice(text("name_hint"));
            } else if (operation.equals("rename")) {
                HudProfiles.rename(id, name);
                this.home(id);
            } else {
                HudProfile created = operation.equals("new") ? HudProfiles.create(name) : HudProfiles.copy(id, name);
                this.home(created.id());
            }
        });
    }

    private void delete() {
        String id = this.selected.id();
        long rules = HudProfiles.rules().stream().filter(rule -> rule.profileId().equals(id)).count();
        this.confirm(text("delete"), text("delete_hint", name(this.selected), rules), () -> {
            boolean active = id.equals(HudProfiles.current().id());
            HudProfiles.delete(id);
            if (active) {
                this.applied.run();
            } else {
                this.home(HudProfiles.current().id());
            }
        });
    }

    @Nullable
    private static Double parseScale(String value) {
        if (value.isEmpty()) {
            return null;
        }
        if (!value.matches("[0-9]+(?:\\.[0-9]*)?")) {
            throw new IllegalArgumentException("Expected a HUD scale percentage");
        }
        BigDecimal percent = new BigDecimal(value);
        if (percent.compareTo(BigDecimal.valueOf(25)) < 0 || percent.compareTo(BigDecimal.valueOf(400)) > 0) {
            throw new IllegalArgumentException("Invalid HUD scale percentage");
        }
        return percent.movePointLeft(2).doubleValue();
    }

    private void editScale() {
        Double multiplier = this.selected.multiplier();
        this.prompt(name(this.selected), text("scale"), text("scale_hint"), multiplier == null ? "" : percent(multiplier), 24, value -> {
            HudProfiles.setMultiplier(this.selected.id(), parseScale(value));
            this.changed(this.selected.id());
        });
    }
}
