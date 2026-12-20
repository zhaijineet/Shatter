package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.zhaiji.shatter.client.hud.HudBox;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudPlacement;
import net.zhaiji.shatter.client.hud.HudRule;
import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;
import net.zhaiji.shatter.client.hud.HudSpace;
import net.zhaiji.shatter.client.key.KeyMappings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class HudPanel {
    private enum Page { BASIC, LIST, RENAME, FOLLOW, POSITION, RESET, GLOBAL, CONFIRM, EXIT }
    private record Action(Component label, Runnable perform, boolean enabled) {}
    private static final int MAX_WIDTH = 296;
    private static final int NO_KEY = InputConstants.UNKNOWN.getValue();
    private static final List<Anchor> ANCHORS = List.of(Anchor.TOP_LEFT, Anchor.TOP, Anchor.TOP_RIGHT,
            Anchor.LEFT, Anchor.CENTER, Anchor.RIGHT, Anchor.BOTTOM_LEFT, Anchor.BOTTOM, Anchor.BOTTOM_RIGHT);
    private final Font font = Minecraft.getInstance().font;
    private final HudEditor editor;
    private final HudPanelList list;
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private final HudPanelFocus keyboard = new HudPanelFocus(this);
    private final HudPlacement placement = new HudPlacement();
    private int width;
    private int height;
    private int panelWidth;
    private int half;
    private int left;
    private int top;
    private int bottom;
    private int gridWidth;
    private Page page = Page.BASIC;
    private HudLayout layout;
    private String group = "";
    private List<String> selection = List.of();
    private Component title;
    private Component hint;
    private List<FormattedCharSequence> lines = List.of();
    private ScaleSliderButton slider;
    private Button preview;
    private Button restorePosition;
    private EditBox search;
    private EditBox rename;
    private String renameTarget;
    private String renameValue;
    private EditBox horizontal;
    private EditBox vertical;
    private EditBox scale;
    private EditBox focused;
    private String original;
    private AbstractWidget pressed;
    private int actionKey = NO_KEY;
    private boolean captured;

    HudPanel(HudEditor editor) {
        this.editor = editor;
        this.list = new HudPanelList(editor);
    }

    static Component text(String key, Object... arguments) {
        return Component.translatable("shatter.layout." + key, arguments);
    }

    Component name(String id) {
        return name(id, editor.layout().groupName(id));
    }

    static Component name(String id, String customName) {
        int start = Math.max(id.indexOf(':'), id.lastIndexOf('/')) + 1;
        if (HudLayout.isGroup(id)) {
            return customName.isEmpty() ? text("group_name", id.substring(start)) : Component.literal(customName);
        }
        StringBuilder fallback = new StringBuilder();
        for (String word : id.substring(start).split("[_-]+")) {
            if (!word.isEmpty()) {
                if (!fallback.isEmpty()) {
                    fallback.append(' ');
                }
                fallback.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return Component.translatableWithFallback("shatter.layout.element." + id.replace(':', '.'),
                fallback.isEmpty() ? id : fallback.toString());
    }

    HudPanelFocus init(int width, int height) {
        this.width = width;
        this.height = height;
        panelWidth = Math.max(20, (Math.min(MAX_WIDTH, width - 12) + 4) / 6 * 6 - 4);
        half = (panelWidth - 4) / 2;
        placement.clear();
        rebuild();
        return keyboard;
    }

    Component narrationTitle() {
        return switch (page) {
            case CONFIRM -> text("confirm");
            case EXIT -> text("unsaved");
            default -> title != null ? title : text("open");
        };
    }

    private boolean draggingSlider() {
        return slider != null && pressed == slider;
    }

    List<AbstractWidget> activeWidgets() {
        if (!editor.panelVisible()) {
            return List.of();
        }
        if (draggingSlider()) {
            return List.of(slider);
        }
        return widgets.stream().filter(AbstractWidget::isActive).toList();
    }

    boolean modal() {
        return page != Page.BASIC;
    }

    boolean movable() {
        return page == Page.BASIC || page == Page.POSITION;
    }

    boolean editing() {
        return focused != null || captured || actionKey != NO_KEY;
    }

    private boolean listing() {
        return page == Page.LIST || page == Page.FOLLOW;
    }

    private void open(Page next) {
        if (page == Page.BASIC && next == Page.LIST || next == Page.FOLLOW) {
            list.open(next == Page.FOLLOW);
        } else if (next == Page.BASIC) {
            list.discard();
        }
        page = next;
        keyboard.setFocused(null);
        list.cancelInteraction();
        rebuild();
    }

    void confirmExit() {
        open(Page.EXIT);
    }

    void back() {
        open(switch (page) {
            case CONFIRM -> Page.GLOBAL;
            case GLOBAL, RENAME -> Page.LIST;
            case FOLLOW -> Page.POSITION;
            default -> Page.BASIC;
        });
    }

    void historyRestored(HudLayout previous) {
        list.discardChangedGroups(previous, editor.layout());
        refresh();
    }

    private void refresh() {
        if (!editor.editingInput() && (layout != editor.layout() || !selection.equals(editor.selection()) || !group.equals(editor.groupId()))) {
            rebuild();
        }
    }

    private void rebuild() {
        int index = widgets.indexOf(keyboard.getFocused());
        if (!group.equals(editor.groupId())) {
            page = Page.BASIC;
            index = -1;
        }
        if (!selection.equals(editor.selection())) {
            index = -1;
        }
        keyboard.setFocused(null);
        widgets.clear();
        slider = null;
        preview = null;
        scale = null;
        horizontal = null;
        vertical = null;
        search = null;
        rename = null;
        restorePosition = null;
        lines = List.of();
        hint = null;
        title = null;
        layout = editor.layout();
        selection = editor.selection();
        group = editor.groupId();
        if ((page == Page.RESET || page == Page.POSITION || page == Page.FOLLOW) && !editor.adjustable()
                || page == Page.FOLLOW && editor.relativeTargets().isEmpty()) {
            page = Page.BASIC;
            index = -1;
        }
        left = (width - panelWidth) / 2;
        top = 6;
        switch (page) {
            case BASIC -> buildBasic();
            case LIST, FOLLOW -> buildList();
            case RENAME -> buildRename();
            case EXIT -> buildExit();
            case POSITION -> buildPosition();
            case RESET, GLOBAL, CONFIRM -> buildReset();
        }
        if (index >= 0 && index < widgets.size() && widgets.get(index).active && !(widgets.get(index) instanceof EditBox)) {
            keyboard.setFocused(widgets.get(index));
        }
        place();
    }

    private void place() {
        if (!movable() || editor.editingInput()) {
            return;
        }
        HudPlacement.Position position = placement.place(width, height, panelWidth, bottom - top,
                editor.selectedBoxes(), editor.visibleBoxes());
        int horizontal = position.left() - left;
        int vertical = position.top() - top;
        if (horizontal != 0 || vertical != 0) {
            left = position.left();
            top = position.top();
            bottom += vertical;
            for (AbstractWidget widget : widgets) {
                widget.setPosition(widget.getX() + horizontal, widget.getY() + vertical);
            }
        }
    }

    private Button button(int x, int y, int width, Component label, Runnable action) {
        Button button = Button.builder(label, widget -> action.run()).bounds(x, y, width, 20).build();
        widgets.add(button);
        return button;
    }

    private Component selectionName() {
        if (selection.size() == 1) {
            return name(editor.primary());
        }
        long unlocked = selection.stream().filter(id -> !editor.locked(id)).count();
        if (unlocked > 0 && unlocked != selection.size()) {
            return text(editor.relative() ? "relative_unlocked" : "unlocked", unlocked);
        }
        return text(editor.relative() ? "relative" : "count", selection.size());
    }

    private void buildBasic() {
        boolean editingGroup = editor.editingGroup();
        title = editingGroup ? text("editing_group", name(group)) : null;
        bottom = top + (editingGroup ? 16 : 0);
        List<Action> toolbar = new ArrayList<>();
        if (editingGroup) {
            toolbar.add(new Action(text("exit_group"), editor::back, true));
        }
        toolbar.add(new Action(text(editingGroup ? "choose_members" : "choose"), () -> open(Page.LIST), true));
        toolbar.add(new Action(ScaleLabels.text("preview"), () -> {}, true));
        buttons(toolbar);
        preview = (Button) widgets.getLast();
        if (!KeyMappings.PREVIEW.isUnbound()) {
            preview.setTooltip(Tooltip.create(ScaleLabels.text("preview_hint", KeyMappings.PREVIEW.getTranslatedKeyMessage())));
            preview.setTooltipDelay(Duration.ofMillis(450));
        }
        if (editor.adjustable()) {
            slider = new ScaleSliderButton(left, bottom, panelWidth, editor.percent(), editor.modifiers, editor::previewPercent);
            slider.label(selectionName());
            widgets.add(slider);
            bottom += 24;
        } else if (!selection.isEmpty()) {
            hint = text("locked", selectionName());
            bottom += 16;
        }
        buttons(actions());
        if (!editingGroup) {
            buttons(List.of(new Action(CommonComponents.GUI_CANCEL, editor::back, true),
                    new Action(CommonComponents.GUI_DONE, editor::save, true)));
        }
        bottom -= 4;
    }

    private void buttons(List<Action> actions) {
        int columns = actions.size() == 4 ? 4 : 3;
        int minimum = actions.stream().mapToInt(action -> font.width(action.label()) + 4).max().orElse(0);
        while (columns > 1 && (panelWidth + 4) / columns - 4 < minimum) {
            columns--;
        }
        if (actions.size() == 4 && columns == 3) {
            columns = 2;
        }
        for (int index = 0; index < actions.size();) {
            int count = Math.min(columns, actions.size() - index);
            int stride = (panelWidth + 4) / count;
            for (int column = 0; column < count; column++) {
                Action action = actions.get(index++);
                button(left + column * stride, bottom, stride - 4, action.label(), action.perform()).active = action.enabled();
            }
            bottom += 24;
        }
    }

    private List<Action> actions() {
        List<Action> actions = new ArrayList<>();
        if (editor.editingGroup()) {
            actions.add(new Action(text("ungroup"), editor::ungroup, true));
        }
        if (!editor.adjustable()) {
            return actions;
        }
        HudSpace space = editor.space();
        if (selection.size() == 1) {
            actions.add(new Action(text("locate"), () -> open(Page.POSITION), true));
            if (HudLayout.isGroup(editor.primary())) {
                actions.add(new Action(text("edit_group"), editor::enterGroup, true));
            }
        }
        if (!editor.editingGroup()) {
            List<String> targets = editor.linkTargets();
            if (targets.size() > 1) {
                boolean measured = targets.stream().allMatch(id -> space.box(layout, id) != null);
                if (targets.stream().noneMatch(HudLayout::isGroup) && !editor.hasLink(Link.OVERLAY)) {
                    actions.add(new Action(text("group"), editor::group, measured));
                }
                if (selection.size() > 1) {
                    actions.add(new Action(text("locate"), () -> open(Page.POSITION), measured));
                }
            }
            if (editor.hasLink(Link.OVERLAY)) {
                actions.add(new Action(text("detach"), () -> editor.detach(Link.OVERLAY), true));
            } else if (editor.canRestoreOverlay()) {
                actions.add(new Action(text("relink"), editor::restoreOverlay, true));
            }
        }
        actions.add(new Action(text("reset"), () -> open(Page.RESET),
                editor.canResetSelected() || editor.canResetPosition() || editor.canResetScale()));
        if (space.outside(layout, editor.movable())) {
            actions.add(new Action(text("recover"), editor::recover, true));
        }
        return actions;
    }

    private void buildList() {
        boolean follow = page == Page.FOLLOW;
        boolean options = !follow && !editor.editingGroup();
        title = text(follow ? "follow_target" : editor.editingGroup() ? "members" : "elements");
        int row = height - 26;
        list.init(left, panelWidth, row - (options ? 30 : 6));
        search = new EditBox(font, left, 24, options ? panelWidth - 84 : panelWidth, 20, text("search"));
        search.setMaxLength(128);
        search.setValue(list.query());
        search.setHint(text("search").copy().withStyle(ChatFormatting.GRAY));
        search.setResponder(list::filter);
        search.setTooltip(Tooltip.create(text("search_hint")));
        search.setTooltipDelay(Duration.ofMillis(650));
        widgets.add(search);
        if (options) {
            button(left + panelWidth - 80, 24, 80, text(list.advanced() ? "filter_basic" : "filter_all"), () -> {
                list.toggleAdvanced();
                rebuild();
            });
        }
        widgets.add(list);
        if (follow) {
            button(left, row, panelWidth, CommonComponents.GUI_BACK, this::back);
        } else {
            if (options) {
                button(left, row - 24, panelWidth, text("global_reset"), () -> open(Page.GLOBAL)).active = !layout.empty();
            }
            button(left, row, half, CommonComponents.GUI_CANCEL, this::back);
            button(left + half + 4, row, half, text("confirm_selection"), () -> {
                list.apply();
                open(Page.BASIC);
            });
        }
        bottom = height;
    }

    private void buildExit() {
        lines = font.split(text("unsaved"), panelWidth);
        top = (height - lines.size() * 11 - 56) / 2;
        int row = top + lines.size() * 11 + 12;
        button(left, row, half, text("save_layout"), editor::save);
        button(left + half + 4, row, half, text("discard_layout").copy().withStyle(ChatFormatting.RED), editor::discard);
        button(left, row + 24, panelWidth, text("keep_editing"), this::back);
        bottom = row + 44;
    }

    private void beginRename(String id) {
        finish(false);
        renameTarget = id;
        renameValue = list.groupName(id);
        open(Page.RENAME);
        focus(rename);
    }

    private void buildRename() {
        top = (height - 66) / 2;
        title = text("rename_group");
        rename = new EditBox(font, left, top + 18, panelWidth, 20, title);
        rename.setMaxLength(HudLayout.MAX_GROUP_NAME_LENGTH * 2);
        rename.setFilter(value -> value.codePointCount(0, value.length()) <= HudLayout.MAX_GROUP_NAME_LENGTH);
        rename.setHint(name(renameTarget, "").copy().withStyle(ChatFormatting.GRAY));
        rename.setValue(renameValue);
        rename.setResponder(value -> renameValue = value);
        widgets.add(rename);
        button(left, top + 44, half, CommonComponents.GUI_CANCEL, this::back);
        button(left + half + 4, top + 44, half, CommonComponents.GUI_DONE, this::confirmRename);
        bottom = top + 64;
    }

    private void confirmRename() {
        list.rename(renameTarget, renameValue);
        back();
    }

    private EditBox number(int x, int y, int width, double value, String axis) {
        EditBox input = new EditBox(font, x, y, width, 20, Component.literal(axis));
        input.setMaxLength(16);
        input.setFilter(content -> content.matches("-?[0-9]*(\\.[0-9]*)?"));
        input.setValue(offset(value));
        input.setResponder(content -> {
            if (input == focused) {
                editor.previewOffset(input == horizontal, original.equals(content) ? "" : content);
            }
        });
        widgets.add(input);
        return input;
    }

    private static String offset(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static Component anchorName(Anchor anchor) {
        return text("anchor." + anchor.name().toLowerCase(Locale.ROOT));
    }

    private void buildPosition() {
        if (selection.size() > 1) {
            title = text("position_title", selectionName());
            bottom = top + 16;
        } else {
            buildOffsets();
        }
        List<Action> actions = new ArrayList<>();
        if (!editor.editingGroup()) {
            actions.add(new Action(text("follow"), () -> open(Page.FOLLOW), !editor.relativeTargets().isEmpty()));
            if (editor.hasLink(Link.FOLLOW)) {
                actions.add(new Action(text("unfollow"), () -> {
                    editor.detach(Link.FOLLOW);
                    open(Page.BASIC);
                }, true));
            }
        }
        int resetIndex = widgets.size() + actions.size();
        if (horizontal != null) {
            actions.add(new Action(text("position"), editor::resetPosition, editor.canResetPosition()));
        }
        actions.add(new Action(CommonComponents.GUI_BACK, this::back, true));
        buttons(actions);
        if (horizontal != null) {
            restorePosition = (Button) widgets.get(resetIndex);
        }
        bottom -= 4;
    }

    private void buildOffsets() {
        HudRule rule = editor.positionRule();
        boolean following = rule.link() == Link.FOLLOW;
        String target = editor.movable().getFirst();
        boolean grid = !editor.editingGroup() && !following && editor.space().box(layout, target) != null;
        int stride = (panelWidth + 4) / 4;
        boolean compact = grid && height < 320 && stride >= 68
                && ANCHORS.stream().allMatch(anchor -> font.width(anchorName(anchor)) + 8 <= stride);
        if (!grid || height >= 268) {
            title = following ? text("following", name(rule.parent())) : text("position_title", name(target));
        }
        int row = top + (title == null ? 0 : 16) + (compact ? 12 : 14);
        gridWidth = !grid ? 0 : compact ? 3 * stride - 4 : panelWidth;
        if (grid) {
            int columnWidth = (gridWidth + 4) / 3;
            for (int index = 0; index < ANCHORS.size(); index++) {
                Anchor anchor = ANCHORS.get(index);
                Component label = anchorName(anchor);
                if (anchor == rule.anchor()) {
                    label = label.copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE);
                }
                button(left + index % 3 * columnWidth, row + index / 3 * 24, columnWidth - 4, label, () -> editor.position(anchor));
            }
        }
        if (compact) {
            int column = left + gridWidth + 4;
            int fieldWidth = left + panelWidth - column - 15;
            horizontal = number(column + 15, row + 6, fieldWidth, editor.offsetX(), "X");
            vertical = number(column + 15, row + 42, fieldWidth, editor.offsetY(), "Y");
            bottom = row + 72;
        } else {
            int offsetRow = grid ? row + 86 : row;
            horizontal = number(left + 15, offsetRow, half - 15, editor.offsetX(), "X");
            vertical = number(left + half + 19, offsetRow, half - 15, editor.offsetY(), "Y");
            bottom = offsetRow + 24;
        }
    }

    private void buildReset() {
        top = Math.max(6, height / 2 - 53);
        int row = top + 22;
        if (page == Page.CONFIRM) {
            lines = font.split(text("confirm"), panelWidth);
            top = (height - lines.size() * 11 - 36) / 2;
            row = top + 12 + lines.size() * 11;
            button(left, row, half, text("reset_all").copy().withStyle(ChatFormatting.RED), () -> reset(() -> editor.resetLayout(true)));
            button(left + half + 4, row, half, CommonComponents.GUI_CANCEL, this::back);
        } else if (page == Page.GLOBAL) {
            title = text("global_title");
            button(left, row, panelWidth, text("reset_unlocked"), () -> reset(() -> editor.resetLayout(false)))
                    .active = !layout.resetUnlocked().equals(layout);
            button(left, row + 24, panelWidth, text("all"), () -> open(Page.CONFIRM)).active = !layout.empty();
            button(left, row + 52, panelWidth, CommonComponents.GUI_BACK, this::back);
        } else {
            title = text("reset_title", selectionName());
            button(left, row, half, text("reset_size"), () -> reset(editor::resetScale)).active = editor.canResetScale();
            button(left + half + 4, row, half, text("position"), () -> reset(editor::resetPosition)).active = editor.canResetPosition();
            button(left, row + 24, panelWidth, text(selection.size() > 1 ? "reset_selected" : "reset_element"), () -> reset(editor::resetSelected))
                    .active = editor.canResetSelected();
            button(left, row + 52, panelWidth, CommonComponents.GUI_BACK, this::back);
        }
        bottom = row + 76;
    }

    private void reset(Runnable action) {
        action.run();
        open(Page.BASIC);
    }

    void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refresh();
        if (draggingSlider()) {
            slider.setPercent(editor.percent());
            slider.render(graphics, mouseX, mouseY, partialTick);
            return;
        }
        if (movable()) {
            place();
        } else {
            Screen screen = Minecraft.getInstance().screen;
            if (screen != null) {
                screen.renderBackground(graphics, mouseX, mouseY, partialTick);
            }
        }
        if (page == Page.LIST) {
            Component count = text("count", list.count());
            int split = left + panelWidth - font.width(count);
            AbstractWidget.renderScrollingString(graphics, font, title, left, left, top + 2, split - 6, top + 13, 0xFFFFFF);
            graphics.drawString(font, count, split, top + 3, 0xFFFFFF);
        } else if (title != null) {
            line(graphics, title, top + (listing() ? 2 : 0));
        }
        if (hint != null) {
            line(graphics, hint, preview.getBottom() + 5);
        }
        int row = top;
        for (FormattedCharSequence line : lines) {
            graphics.drawCenteredString(font, line, left + panelWidth / 2, row, 0xFFFFFF);
            row += 11;
        }
        if (page == Page.POSITION && horizontal != null) {
            int heading = top + (title == null ? 0 : 16);
            if (gridWidth > 0) {
                graphics.drawCenteredString(font, text("anchors"), left + gridWidth / 2, heading, 0xFFFFFF);
            }
            if (gridWidth > 0 && gridWidth < panelWidth) {
                graphics.drawCenteredString(font, text("offset"), left + (panelWidth + gridWidth + 4) / 2, heading, 0xFFFFFF);
            } else {
                line(graphics, text("offset"), horizontal.getY() - 14);
            }
            graphics.drawString(font, "X", horizontal.getX() - 13, horizontal.getY() + 6, 0xFFFFFF);
            graphics.drawString(font, "Y", vertical.getX() - 13, vertical.getY() + 6, 0xFFFFFF);
        }
        for (AbstractWidget widget : widgets) {
            widget.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    private void line(GuiGraphics graphics, Component message, int y) {
        AbstractWidget.renderScrollingString(graphics, font, message, left, y, left + panelWidth, y + 11, 0xFFFFFF);
    }

    void label(GuiGraphics graphics, Component message, HudBox box) {
        FormattedCharSequence label = Language.getInstance().getVisualOrder(font.substrByWidth(message, width - 8));
        int length = font.width(label);
        int x = Math.clamp((int) box.centerX() - length / 2, 4, width - length - 4);
        int above = (int) box.top() - 19;
        int below = (int) box.bottom() + 10;
        boolean overlaps = x + length >= left && x <= left + panelWidth;
        int y = above < 3 || overlaps && above >= top - 12 && above < bottom && below < height - 12 ? below : above;
        if (overlaps && y >= top - 12 && y < bottom && box.bottom() < top) {
            y = Math.min(bottom + 4, height - 12);
        }
        y = Math.clamp(y, 3, height - 12);
        graphics.fill(x - 3, y - 2, x + length + 3, y + 10, 0x99000000);
        graphics.drawString(font, label, x, y, 0xFFFFFF);
    }

    private AbstractWidget at(double mouseX, double mouseY) {
        for (AbstractWidget widget : widgets) {
            if (widget.visible && mouseX >= widget.getX() && mouseX < widget.getRight()
                    && mouseY >= widget.getY() && mouseY < widget.getBottom()) {
                return widget;
            }
        }
        return null;
    }

    boolean blocks(double mouseX, double mouseY) {
        return editing() || modal() || at(mouseX, mouseY) != null;
    }

    private void enterScale() {
        scale = slider.input();
        widgets.set(widgets.indexOf(slider), scale);
        focus(scale);
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        refresh();
        if (captured || actionKey != NO_KEY) {
            return true;
        }
        AbstractWidget target = at(mouseX, mouseY);
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && page == Page.LIST && target == list) {
            String id = list.renameTarget(mouseX, mouseY);
            if (id != null) {
                beginRename(id);
            }
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && slider != null && target == slider) {
            enterScale();
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            return focused != null;
        }
        if (target != focused && focused != null) {
            boolean typingScale = focused == scale;
            finish(true);
            if (typingScale) {
                rebuild();
                return true;
            }
        }
        if (focused == null) {
            keyboard.setFocused(target == slider ? slider : null);
        }
        if (target == null && !modal()) {
            return false;
        }
        if (target != null && target == preview) {
            editor.preview(InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        captured = true;
        if (target == list) {
            list.press(mouseX, mouseY);
        } else if (target != null && target.active) {
            pressed = target;
            if (target == slider) {
                editor.beginSlider();
                slider.mouseClicked(mouseX, mouseY, button);
            } else if (target instanceof EditBox input) {
                if (input != focused) {
                    focus(input);
                } else {
                    input.mouseClicked(mouseX, mouseY, button);
                }
            }
        }
        return true;
    }

    boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (!captured || button != InputConstants.MOUSE_BUTTON_LEFT) {
            return modal();
        }
        captured = false;
        AbstractWidget target = pressed;
        pressed = null;
        if (target != null && target == slider) {
            slider.mouseReleased(mouseX, mouseY, button);
            editor.endControl(true);
            slider.setPercent(editor.percent());
        } else if (target instanceof Button) {
            target.mouseClicked(mouseX, mouseY, button);
        } else if (target == null && listing() && list.release(mouseX, mouseY)) {
            open(Page.BASIC);
        }
        refresh();
        return true;
    }

    boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (captured && button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (draggingSlider()) {
                slider.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            } else if (listing()) {
                list.drag(mouseY);
            }
        }
        return captured || modal();
    }

    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (captured || scale != null || actionKey != NO_KEY) {
            return true;
        }
        if (listing()) {
            list.scroll(amount);
        } else if (slider != null && at(mouseX, mouseY) == slider) {
            editor.scrollSize(amount);
        }
        return blocks(mouseX, mouseY);
    }

    private void focus(EditBox input) {
        focused = input;
        original = input.getValue();
        keyboard.setFocused(input);
        if (input != search) {
            input.moveCursorToEnd(false);
            input.setHighlightPos(0);
        }
    }

    private void finish(boolean commit) {
        EditBox input = focused;
        if (input == null) {
            return;
        }
        keyboard.setFocused(null);
        focused = null;
        String value = input.getValue();
        if (input == search || input == rename) {
            return;
        }
        if (input == scale) {
            if (commit && !original.equals(value)) {
                editor.setPercent(slider.inputPercent(input));
            }
            widgets.set(widgets.indexOf(input), slider);
            scale = null;
            keyboard.setFocused(slider);
            return;
        }
        editor.endControl(commit);
        input.setValue(offset(input == horizontal ? editor.offsetX() : editor.offsetY()));
        restorePosition.active = editor.canResetPosition();
    }

    boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (captured) {
            if (keyCode == InputConstants.KEY_ESCAPE) {
                cancelInteraction();
                rebuild();
            }
            return true;
        }
        if (actionKey != NO_KEY) {
            return true;
        }
        if (focused != null) {
            if (keyCode == InputConstants.KEY_TAB) {
                EditBox previous = focused;
                finish(true);
                if (!keyboard.isFocused()) {
                    keyboard.setFocused(previous);
                }
            } else {
                if (keyCode == InputConstants.KEY_ESCAPE || keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
                    actionKey = keyCode;
                } else {
                    focused.keyPressed(keyCode, scanCode, modifiers);
                }
                return true;
            }
        }
        if (keyCode == InputConstants.KEY_ESCAPE) {
            actionKey = keyCode;
            return true;
        }
        if (CommonInputs.selected(keyCode) && keyboard.isFocused()) {
            if (keyboard.getFocused() == preview) {
                editor.preview(InputConstants.getKey(keyCode, scanCode));
            } else {
                actionKey = keyCode;
            }
            return true;
        }
        if (slider != null && slider.isFocused() && (keyCode == InputConstants.KEY_LEFT || keyCode == InputConstants.KEY_RIGHT)) {
            slider.keyPressed(keyCode, scanCode, modifiers);
            slider.setPercent(editor.percent());
            return true;
        }
        if (keyCode == InputConstants.KEY_F2 && list.isFocused() && page == Page.LIST) {
            String id = list.renameTarget();
            if (id != null) {
                beginRename(id);
            }
            return true;
        }
        if (list.isFocused() && list.move(keyCode)) {
            return true;
        }
        if (keyboard.navigate(keyCode, modifiers, movable())) {
            if (keyboard.getFocused() instanceof EditBox input) {
                focus(input);
            }
            return true;
        }
        return page == Page.EXIT || page == Page.RENAME;
    }

    boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode != actionKey || actionKey == NO_KEY) {
            return false;
        }
        actionKey = NO_KEY;
        if (focused != null) {
            if (focused == rename) {
                finish(false);
                if (keyCode == InputConstants.KEY_ESCAPE) {
                    back();
                } else {
                    confirmRename();
                }
                return true;
            }
            boolean cancelList = focused == search && keyCode == InputConstants.KEY_ESCAPE;
            finish(keyCode != InputConstants.KEY_ESCAPE);
            if (cancelList) {
                back();
            }
        } else if (keyCode == InputConstants.KEY_ESCAPE) {
            if (modal()) {
                back();
            } else {
                editor.back();
            }
        } else if (list.isFocused()) {
            if (list.activate()) {
                open(Page.BASIC);
            }
        } else if (slider != null && slider.isFocused()) {
            enterScale();
        } else if (keyboard.getFocused() instanceof Button button) {
            button.keyPressed(keyCode, scanCode, modifiers);
        }
        refresh();
        return true;
    }

    boolean charTyped(char character, int modifiers) {
        if (focused != null && actionKey == NO_KEY) {
            focused.charTyped(character, modifiers);
        }
        return modal() || editing();
    }

    void cancelInteraction() {
        finish(false);
        if (draggingSlider()) {
            editor.endControl(false);
            slider.setPercent(editor.percent());
        }
        captured = false;
        pressed = null;
        actionKey = NO_KEY;
        keyboard.setFocused(null);
        list.cancelInteraction();
    }
}
