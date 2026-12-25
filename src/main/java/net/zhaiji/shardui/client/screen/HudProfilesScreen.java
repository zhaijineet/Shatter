package net.zhaiji.shardui.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.zhaiji.shardui.client.hud.HudProfile;
import net.zhaiji.shardui.client.hud.HudProfiles;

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
    private HudProfileList profileList;
    private Component heading;
    private Component hint;
    private Component notice;
    private EditBox search;
    private HudSearchMenu suggestions;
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
        return Component.translatable("shardui.profiles." + key, arguments);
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
        this.search = null;
        this.suggestions = null;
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
            this.cancelListClick();
            this.actionKey = -1;
            if (this.getFocused() instanceof AbstractSelectionList<?> list) {
                list.setFocused(null);
            }
        }
        super.setFocused(listener);
    }

    void searchMenu(EditBox input, HudShareList list) {
        this.search = input;
        this.suggestions = new HudSearchMenu(input, list::namespaces);
    }

    private void cancelListClick() {
        if (this.getFocused() instanceof HudProfileList list) {
            list.cancelClick();
            this.setDragging(false);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        this.cancelListClick();
        if (this.suggestions != null && this.search.isFocused() && this.suggestions.key(keyCode, modifiers)) {
            return true;
        }
        if (this.actionKey != -1) {
            return true;
        }
        boolean submit = this.inputSubmit != null && this.getFocused() instanceof EditBox
                && (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER);
        if (keyCode == InputConstants.KEY_ESCAPE || submit || CommonInputs.selected(keyCode) && !(this.getFocused() instanceof EditBox)) {
            this.actionKey = keyCode;
            return true;
        }
        boolean searching = this.suggestions != null && this.search.isFocused();
        boolean handled = super.keyPressed(keyCode, scanCode, modifiers);
        if (!searching && this.suggestions != null && this.search.isFocused()) {
            this.suggestions.open();
        }
        return handled;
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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.suggestions != null && this.suggestions.press(mouseX, mouseY, button)) {
            return true;
        }
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (this.suggestions != null && this.search.isMouseOver(mouseX, mouseY) && this.search.isFocused()) {
            this.suggestions.open();
        }
        return handled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return this.suggestions != null && this.suggestions.scroll(mouseX, mouseY, scrollY)
                || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void tick() {
        if (!this.minecraft.isWindowActive()) {
            this.cancelListClick();
            this.actionKey = -1;
            this.setDragging(false);
            if (this.suggestions != null) {
                this.suggestions.close();
            }
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return this.suggestions != null && this.suggestions.release(mouseX, mouseY, button)
                || this.isDragging() && super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        if (this.pages.size() == 1) {
            this.parent.syncProfile();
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
        if (!id.equals(this.selected.id())) {
            this.profileList = null;
        }
        this.selected = HudProfiles.all().stream().filter(profile -> profile.id().equals(id)).findFirst().orElse(HudProfiles.current());
        while (this.pages.size() > 1) {
            this.pages.pop();
        }
        if (this.minecraft != null && this.minecraft.screen == this) {
            this.refresh();
        }
    }

    void guard(HudProfile profile, @Nullable Double incomingScale, Runnable action) {
        String affectedId = profile.id();
        if (!this.scaleChanged(profile) || incomingScale != null && incomingScale == this.parent.profileMultiplier(profile)) {
            action.run();
            return;
        }
        this.open(() -> {
            this.form(3);
            this.header(text("draft.title"), text("draft.hint", ScaleLabels.text("profile_scale", this.parent.scaleChange(profile))));
            this.button(2, 0, 1, text("draft.save"), () -> {
                if (!this.parent.saveScaleDraft(affectedId)) {
                    this.notice(text("draft.failed"));
                    return;
                }
                this.home(affectedId);
            });
            this.button(1, 0, 1, text("draft.discard"), action);
            if (affectedId.equals(HudProfiles.current().id())) {
                this.button(0, 0, 1, text("draft.continue"), () -> {
                    this.parent.syncProfile();
                    this.minecraft.setScreen(this.parent);
                });
            } else {
                this.button(0, 0, 1, text("draft.back"), () -> this.home(affectedId));
            }
        });
    }

    void changed(String id, boolean scaleReplaced) {
        if (scaleReplaced) {
            this.parent.profilesModified(id);
        }
        this.home(id);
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
        boolean overMenu = this.suggestions != null && this.suggestions.contains(mouseX, mouseY);
        super.render(graphics, overMenu ? -1 : mouseX, overMenu ? -1 : mouseY, partialTick);
        AbstractWidget.renderScrollingString(graphics, this.font, this.heading, 6, this.headerTop + 1, this.width - 6, this.headerTop + 18, 0xFFFFFF);
        AbstractWidget.renderScrollingString(graphics, this.font, this.notice == null ? this.hint : this.notice,
                6, this.headerTop + 18, this.width - 6, this.headerTop + 32, this.notice == null ? 0xCCCCCC : 0xFFFF80);
        if (this.suggestions != null) {
            this.suggestions.render(graphics, mouseX, mouseY);
        }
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

    void widget(AbstractWidget widget) {
        this.addRenderableWidget(widget);
    }

    void draw(Renderable renderable) {
        this.addRenderableOnly(renderable);
    }

    HudProfileList list(int footerRows) {
        return this.addRenderableWidget(new HudProfileList(this.minecraft, this.width, 36, this.top(footerRows - 1) - 42));
    }

    HudShareList shareList(int footerRows, HudShareList.BrowseState state) {
        return this.addRenderableWidget(new HudShareList(this.minecraft, this.width, 36, this.top(footerRows - 1) - 42, state));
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
        int left = this.left(1, 3);
        EditBox input = this.addRenderableWidget(new EditBox(this.font, left, this.top(row), this.left(1, 1) - left - 4, this.stride - 4, label));
        input.setMaxLength(length);
        input.setValue(value);
        input.setResponder(change);
        return input;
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
        boolean automatic = HudProfiles.automatic();
        this.header(this.title, writable ? this.status(automatic) : text("readonly"));
        HudProfileList list = this.list(3);
        for (HudProfile profile : profiles) {
            MutableComponent label = name(profile).copy();
            if (profile.id().equals(HudProfiles.current().id())) {
                label.append(text("current").withStyle(ChatFormatting.GREEN));
            }
            if (automatic && profile.id().equals(HudProfiles.defaultId())) {
                label.append(text("fallback").withStyle(ChatFormatting.YELLOW));
            }
            int slot = HudProfiles.slot(profile.id());
            Component multiplier = this.profileScale(profile);
            Component detail = slot < 0 ? multiplier : text("slot.detail", slot, multiplier);
            list.add(label, this.scaleChanged(profile) ? this.profileSummary(profile) : null, detail);
        }
        Button mode = this.button(2, 0, 2, text(automatic ? "mode.automatic" : "mode.manual"), () -> {
            HudProfiles.setAutomatic(!automatic);
            this.parent.syncProfile();
            this.refresh();
        });
        mode.active = writable;
        mode.setTooltip(Tooltip.create(text(automatic ? "mode.automatic_hint" : "mode.manual_hint")));
        Button apply = this.button(2, 1, 2, text(automatic ? "edit_selected" : "use"), automatic ? this::editSelected : this::useSelected);
        this.createButton(1, 3, "new");
        this.button(1, 1, 3, text("import"), () -> new HudProfileShare(this, this.selected).importSource()).active = writable;
        this.button(1, 2, 3, text("manage"), () -> this.open(this::manage));
        int columns = automatic ? 3 : 2;
        if (automatic) {
            this.button(0, 0, columns, text("rules"), () -> this.open(new HudProfileRules(this, this.selected)::show)).active = writable;
        }
        this.button(0, columns - 2, columns, text("effects"), () -> this.open(new HudProfileEffects(this)::show)).active = writable;
        this.button(0, columns - 1, columns, CommonComponents.GUI_BACK, this::onClose);
        list.onDoubleClick(() -> apply);
        list.onSelect(profiles.indexOf(this.selected), index -> {
            this.selected = profiles.get(index);
            apply.active = writable && (automatic || HudProfiles.wouldChangeSelection(this.selected.id()));
        });
        if (this.profileList != null) {
            list.setScrollAmount(this.profileList.getScrollAmount());
        }
        this.profileList = list;
    }

    private Component status(boolean automatic) {
        HudProfile current = HudProfiles.current();
        if (!automatic) {
            return text("active", name(current));
        }
        var rule = HudProfiles.matchedRule();
        if (rule != null && rule.profileId().equals(current.id())) {
            return text("matched", name(current), HudProfileRules.condition(rule));
        }
        return text("automatic", name(current));
    }

    private void useSelected() {
        HudProfiles.use(this.selected.id());
        this.parent.syncProfile();
        this.refresh();
    }

    private void editSelected() {
        this.parent.editProfile(this, this.selected.id());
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
        boolean automatic = HudProfiles.automatic();
        this.form(automatic ? 5 : 4);
        this.header(text("manage"), this.profileSummary(this.selected));
        if (automatic) {
            Button fallback = this.button(4, 0, 1, text("default"), () -> {
                HudProfiles.setDefault(id);
                this.refresh();
            });
            fallback.active = writable && !id.equals(HudProfiles.defaultId());
            fallback.setTooltip(Tooltip.create(text("default_hint")));
        }
        this.createButton(3, 2, "copy");
        this.button(3, 1, 2, text("rename"), () -> this.editName("rename")).active = writable;
        this.button(2, 0, 2, text("edit_layout"), this::editSelected).active = writable;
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

    private void editName(String operation) {
        String id = this.selected.id();
        boolean create = operation.equals("new");
        Component hint = operation.equals("copy") && this.scaleChanged(this.selected)
                ? text("copy.saved_scale", scale(this.selected.multiplier())) : Component.empty();
        this.prompt(text(operation), text("label"), hint, create ? "" : this.selected.name(), 32, name -> {
            if (create) {
                this.home(HudProfiles.create(name).id());
            } else if (operation.equals("rename")) {
                HudProfiles.rename(id, name);
                this.home(id);
            } else {
                this.home(HudProfiles.copy(id, name).id());
            }
        });
    }

    private void delete() {
        String id = this.selected.id();
        long rules = HudProfiles.rules().stream().filter(rule -> rule.profileId().equals(id)).count();
        this.confirm(text("delete"), text("delete_hint", name(this.selected), rules), () -> this.guard(this.selected, null, () -> {
            HudProfiles.delete(id);
            this.parent.profileDeleted(id);
            this.home(HudProfiles.current().id());
        }));
    }
}
