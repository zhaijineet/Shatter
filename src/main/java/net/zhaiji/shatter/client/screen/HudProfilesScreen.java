package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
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
    private final ScaleAdjustmentScreen parent;
    private final Deque<Runnable> pages = new ArrayDeque<>();
    private HudProfile selected;
    private Component heading;
    private Component hint;
    private Component notice;
    private EditBox initialInput;
    private Button inputSubmit;
    private int headerTop;
    private int panelBottom;
    private int actionKey = -1;
    private int stride;
    private int panelWidth;

    public HudProfilesScreen(ScaleAdjustmentScreen parent) {
        super(text("title"));
        this.parent = parent;
        this.selected = HudProfiles.current();
        this.pages.push(this::profiles);
    }

    static MutableComponent text(String key, Object... arguments) {
        return Component.translatable("shatter.profiles." + key, arguments);
    }

    private static String displayName(HudProfile profile) {
        return HudProfiles.hasInitialName(profile) ? text("default_name").getString() : profile.name();
    }

    public static Component name(HudProfile profile) {
        String name = displayName(profile);
        int prefix = 0;
        for (HudProfile other : HudProfiles.all()) {
            if (!other.id().equals(profile.id()) && displayName(other).equals(name)) {
                prefix = Math.max(8, prefix);
                while (other.id().regionMatches(0, profile.id(), 0, prefix)) {
                    prefix++;
                }
            }
        }
        return prefix == 0 ? Component.literal(name) : text("name", name, profile.id().substring(0, prefix));
    }

    static Component scale(double multiplier) {
        return Component.literal(BigDecimal.valueOf(multiplier).movePointRight(2).stripTrailingZeros().toPlainString() + "%");
    }

    @Override
    protected void init() {
        this.stride = Math.clamp((this.height - 80) / 4, 18, 24);
        this.panelWidth = Math.min(this.width - 12, 360);
        this.actionKey = -1;
        this.setDragging(false);
        this.initialInput = null;
        this.inputSubmit = null;
        this.headerTop = 0;
        this.panelBottom = this.height - 2;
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
            if (this.getFocused() instanceof AbstractSelectionList<?> list) {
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
        boolean submit = this.inputSubmit != null && this.getFocused() instanceof EditBox
                && (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER);
        if (keyCode == InputConstants.KEY_ESCAPE || submit || CommonInputs.selected(keyCode) && !(this.getFocused() instanceof EditBox)) {
            this.actionKey = keyCode;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (this.actionKey == keyCode && keyCode != -1) {
            this.actionKey = -1;
            if (this.inputSubmit != null && this.getFocused() instanceof EditBox && keyCode != InputConstants.KEY_ESCAPE) {
                return this.inputSubmit.keyPressed(keyCode, scanCode, modifiers);
            }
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
        this.rebuildWidgets();
    }

    void home(String id) {
        this.selected = HudProfiles.all().stream().filter(profile -> profile.id().equals(id)).findFirst().orElse(HudProfiles.current());
        while (this.pages.size() > 1) {
            this.pages.pop();
        }
        this.refresh();
    }

    void guard(String affectedId, Runnable action) {
        if (!this.parent.scaleChanged(affectedId)) {
            action.run();
            return;
        }
        this.open(() -> {
            this.form(3);
            this.header(text("draft.title"), text("draft.hint", this.parent.scaleScope(affectedId)));
            this.button(2, 0, 1, text("draft.save"), () -> {
                if (!this.parent.saveScaleDraft(affectedId)) {
                    this.notice(text("draft.failed"));
                    return;
                }
                this.home(affectedId);
            });
            this.button(1, 0, 1, text("draft.discard"), action);
            if (affectedId.equals(HudProfiles.current().id())) {
                this.button(0, 0, 1, text("draft.continue"), () -> this.minecraft.setScreen(this.parent));
            } else {
                this.button(0, 0, 1, text("draft.back"), () -> this.home(affectedId));
            }
        });
    }

    void changed(String id, boolean scaleReplaced) {
        if (scaleReplaced) {
            this.parent.profilesModified(id);
        }
        if (id.equals(HudProfiles.current().id())) {
            this.parent.profilesApplied();
        } else {
            this.home(id);
        }
    }

    void header(Component heading, Component hint) {
        this.notice = null;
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
        AbstractWidget.renderScrollingString(graphics, this.font, this.heading, 6, this.headerTop + 1, this.width - 6, this.headerTop + 18, 0xFFFFFF);
        AbstractWidget.renderScrollingString(graphics, this.font, this.notice == null ? this.hint : this.notice,
                6, this.headerTop + 18, this.width - 6, this.headerTop + 32, this.notice == null ? 0xCCCCCC : 0xFFFF80);
    }

    void form(int rows) {
        this.center(40 + rows * this.stride);
    }

    private void center(int height) {
        this.headerTop = Math.max(0, (this.height - height) / 2);
        this.panelBottom = Math.min(this.height - 2, this.headerTop + height);
    }

    private int top(int row) {
        return this.panelBottom - (row + 1) * this.stride;
    }

    private int left(int column, int columns) {
        return (this.width - this.panelWidth) / 2 + (this.panelWidth + 4) * column / columns;
    }

    HudProfileList list(int footerRows) {
        return this.addRenderableWidget(new HudProfileList(this.minecraft, this.width, 36, this.top(footerRows - 1) - 42));
    }

    HudShareList shareList(int footerRows) {
        return this.addRenderableWidget(new HudShareList(this.minecraft, this.width, 36, this.top(footerRows - 1) - 42));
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
        this.addRenderableOnly((graphics, mouseX, mouseY, partialTick) -> AbstractWidget.renderScrollingString(graphics, this.font,
                label, this.left(0, 1), this.top(row), this.left(1, 3) - 5, this.top(row) + this.stride - 4, 0xFFFFFF));
        return this.inputField(row, label, value, length, change);
    }

    EditBox inputField(int row, Component label, String value, int length, Consumer<String> change) {
        int left = this.left(1, 3);
        EditBox input = this.addRenderableWidget(new EditBox(this.font, left, this.top(row), this.left(1, 1) - left - 4, this.stride - 4, label));
        input.setMaxLength(length);
        input.setValue(value);
        input.setResponder(change);
        return input;
    }

    void submitOnEnter(Button button) {
        this.inputSubmit = button;
    }

    void prompt(Component heading, Component label, Component hint, String value, int length, Consumer<String> submit) {
        StringBuilder draft = new StringBuilder(value);
        this.open(() -> {
            this.form(2);
            this.header(heading, hint);
            this.initialInput = this.input(1, label, draft.toString(), length, input -> {
                draft.replace(0, draft.length(), input);
                this.inputSubmit.active = !input.isBlank();
            });
            this.initialInput.setHighlightPos(0);
            this.button(0, 0, 2, CommonComponents.GUI_CANCEL, this::onClose);
            this.inputSubmit = this.button(0, 1, 2, CommonComponents.GUI_DONE, () -> submit.accept(draft.toString().strip()));
            this.inputSubmit.active = !draft.toString().isBlank();
        });
    }

    void confirm(Component heading, Component warning, Runnable accept) {
        this.open(() -> {
            this.header(heading, text("irreversible"));
            var lines = this.font.split(warning, this.panelWidth);
            this.center(48 + lines.size() * 11 + this.stride);
            this.addRenderableOnly((graphics, mouseX, mouseY, partialTick) -> {
                int top = this.headerTop + 38;
                for (var line : lines) {
                    graphics.drawCenteredString(this.font, line, this.width / 2, top, 0xFFFFFF);
                    top += 11;
                }
            });
            this.button(0, 0, 2, CommonComponents.GUI_CANCEL, this::onClose);
            this.button(0, 1, 2, CommonComponents.GUI_YES, accept).setTooltip(Tooltip.create(warning));
        });
    }

    boolean scaleChanged(HudProfile profile) {
        return this.parent.scaleChanged(profile.id());
    }

    private Component profileScale(HudProfile profile) {
        Component value = scale(this.parent.profileMultiplier(profile));
        return this.scaleChanged(profile) ? text("draft.value", value).withStyle(ChatFormatting.YELLOW) : value;
    }

    private Component profileSummary(HudProfile profile) {
        return text(this.scaleChanged(profile) ? "draft.scale" : "multiplier", name(profile), this.profileScale(profile));
    }

    private void profiles() {
        List<HudProfile> profiles = HudProfiles.all();
        boolean writable = HudProfiles.writable();
        String pinned = HudProfiles.pinnedId();
        boolean automatic = HudProfiles.hasEnabledRules();
        boolean paused = automatic && pinned != null;
        String status = paused ? "pinned" : automatic ? "automatic" : "active";
        this.header(this.title, writable ? text(status, name(HudProfiles.current())) : text("readonly"));
        HudProfileList list = this.list(3);
        for (HudProfile profile : profiles) {
            MutableComponent label = name(profile).copy();
            if (profile.id().equals(HudProfiles.current().id())) {
                label.append(text("current").withStyle(ChatFormatting.GREEN));
            }
            if (profile.id().equals(HudProfiles.defaultId())) {
                label.append(text("fallback").withStyle(ChatFormatting.YELLOW));
            }
            int slot = HudProfiles.slot(profile.id());
            Component multiplier = this.profileScale(profile);
            Component detail = slot < 0 ? multiplier : text("slot.detail", slot, multiplier);
            list.add(label, this.profileSummary(profile), detail);
        }
        Button use = this.button(2, 0, paused ? 2 : 1, text(automatic ? "pin" : "use"), () -> this.select(this.selected.id()));
        if (paused) {
            this.button(2, 1, 2, text("auto"), () -> this.select(null));
        }
        this.createButton(1, 3, "new");
        this.button(1, 1, 3, text("import"), () -> new HudProfileShare(this, this.selected).importSource()).active = writable;
        this.button(1, 2, 3, text("manage"), () -> this.open(this::manage));
        this.button(0, 0, 2, text("rules"), () -> this.open(new HudProfileRules(this, this.selected)::show)).active = writable;
        this.button(0, 1, 2, CommonComponents.GUI_BACK, this::onClose);
        list.onSelect(profiles.indexOf(this.selected), index -> {
            this.selected = profiles.get(index);
            use.active = writable && HudProfiles.wouldChangeSelection(this.selected.id());
        });
    }

    private void select(@Nullable String id) {
        if (id == null) {
            HudProfiles.select(null);
        } else {
            HudProfiles.use(id);
        }
        this.parent.profilesApplied();
    }

    private void createButton(int row, int columns, String operation) {
        int count = HudProfiles.all().size();
        boolean full = count >= HudProfiles.MAX_PROFILES;
        Component label = full ? text("limit", text(operation), count, HudProfiles.MAX_PROFILES) : text(operation);
        Button button = this.button(row, 0, columns, label, () -> this.editName(operation));
        button.active = HudProfiles.writable() && !full;
        if (full) {
            button.setTooltip(Tooltip.create(text("full", HudProfiles.MAX_PROFILES)));
        }
    }

    private void manage() {
        String id = this.selected.id();
        boolean writable = HudProfiles.writable();
        boolean missing = !HudProfiles.missing(id).isEmpty();
        this.form(4);
        this.header(text("manage"), this.profileSummary(this.selected));
        this.createButton(3, 2, "copy");
        this.button(3, 1, 2, text("rename"), () -> this.editName("rename")).active = writable;
        this.button(2, 0, 2, text("default"), this::setDefault).active = writable && !id.equals(HudProfiles.defaultId());
        int slot = HudProfiles.slot(id);
        this.button(2, 1, 2, text("slot", slot < 0 ? text("slot.none") : slot),
                () -> this.open(new HudProfileSlots(this, this.selected)::show)).active = writable;
        this.button(1, 0, missing ? 2 : 1, text("export"), () -> new HudProfileShare(this, this.selected).export());
        if (missing) {
            this.button(1, 1, 2, text("clean"), () -> new HudProfileShare(this, this.selected).clean()).active = writable;
        }
        this.button(0, 0, 2, text("delete"), this::delete).active = writable && HudProfiles.all().size() > 1;
        this.button(0, 1, 2, CommonComponents.GUI_BACK, this::onClose);
    }

    private void setDefault() {
        String id = this.selected.id();
        String current = HudProfiles.current().id();
        HudProfiles.setDefault(id);
        if (!current.equals(HudProfiles.current().id())) {
            this.parent.profilesApplied();
        } else {
            this.home(id);
        }
    }

    private void editName(String operation) {
        String id = this.selected.id();
        boolean create = operation.equals("new");
        Component hint = Component.empty();
        if (create) {
            hint = text(HudProfiles.hasEnabledRules() ? "new_pin_hint" : "new_hint");
        } else if (operation.equals("copy") && this.scaleChanged(this.selected)) {
            hint = text("copy.saved_scale", scale(this.selected.multiplier()));
        }
        this.prompt(text(operation), text("label"), hint, create ? "" : this.selected.name(), 32, name -> {
            if (create) {
                HudProfile created = HudProfiles.create(name);
                try {
                    HudProfiles.use(created.id());
                } catch (IllegalStateException exception) {
                    this.home(created.id());
                    this.notice(text("created"));
                    return;
                }
                this.parent.profilesApplied();
            } else if (operation.equals("rename")) {
                HudProfiles.rename(id, name);
                this.home(id);
            } else {
                this.home(HudProfiles.copy(id, name).id());
                this.notice(text("copy.done"));
            }
        });
    }

    private void delete() {
        String id = this.selected.id();
        long rules = HudProfiles.rules().stream().filter(rule -> rule.profileId().equals(id)).count();
        this.confirm(text("delete"), text("delete_hint", name(this.selected), rules), () -> this.guard(id, () -> {
            boolean active = id.equals(HudProfiles.current().id());
            HudProfiles.delete(id);
            this.parent.profilesModified(id);
            if (active) {
                this.parent.profilesApplied();
            } else {
                this.home(HudProfiles.current().id());
            }
        }));
    }
}
