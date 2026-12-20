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
import net.zhaiji.shatter.client.hud.HudAlignment;
import net.zhaiji.shatter.client.hud.HudCapture;
import net.zhaiji.shatter.client.hud.HudBox;
import net.zhaiji.shatter.client.hud.HudLayers;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudPlacement;
import net.zhaiji.shatter.client.hud.HudRule;
import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;
import net.zhaiji.shatter.client.key.KeyMappings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class HudPanel {
    private enum Page { BASIC, LIST, RENAME, FOLLOW, TARGET, FOLLOWERS, POSITION, RESET, GLOBAL, CONFIRM, EXIT,
        CAPTURE, TOOLS, DETAILS, ALIGN }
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
    private static final List<Integer> DURATIONS = List.of(15, 30, 60, 120, 0);
    private int duration = 30;
    private int captureSeconds;
    private boolean capturing;
    private HudAlignment.Reference reference = HudAlignment.Reference.SELECTION;
    private String referenceId = "";
    private EditBox gap;
    private String spacing = "4";
    private Link targetMode = Link.NONE;
    private HudLayers.Origin origin;
    private List<String> registered = List.of();
    private boolean measured;
    private HudLayout layout;
    private String group = "";
    private List<String> selection = List.of();
    private Component title;
    private final List<Component> information = new ArrayList<>();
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
        Component heading = switch (page) {
            case CONFIRM -> text("confirm");
            case EXIT -> text("unsaved");
            case TOOLS -> text("tools_unsaved");
            default -> title != null ? title : text("open");
        };
        return information.isEmpty() ? heading : CommonComponents.joinForNarration(heading, CommonComponents.joinLines(information));
    }

    static Component mode(Link link) {
        return text(link == Link.FULL ? "follow_full" : "follow_position");
    }

    static Component follower(Component name, HudRule rule) {
        return text("follower", name, mode(rule.link()));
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
        return page == Page.LIST || page == Page.TARGET || page == Page.FOLLOWERS;
    }

    private void open(Page next) {
        if ((page == Page.BASIC || page == Page.CAPTURE) && next == Page.LIST || next == Page.TARGET || next == Page.FOLLOWERS) {
            list.open(next == Page.TARGET ? targetMode : Link.NONE, next == Page.FOLLOWERS);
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
            case TARGET -> Page.FOLLOW;
            default -> Page.BASIC;
        });
    }

    void historyRestored(HudLayout previous) {
        list.discardChangedGroups(previous, editor.layout());
        refresh();
    }

    private HudLayers.Origin origin() {
        return selection.size() == 1 && !HudLayout.isGroup(editor.primary()) ? HudLayers.origin(editor.primary()) : null;
    }

    private boolean measured() {
        return selection.stream().allMatch(id -> editor.locked(id) || editor.measured(id));
    }

    private void refresh() {
        if (!editor.editingInput() && (layout != editor.layout() || !selection.equals(editor.selection()) || !group.equals(editor.groupId())
                || page == Page.CAPTURE && capturing != HudCapture.active() || registered != HudLayers.ids() || origin != origin() || measured != measured())) {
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
        gap = null;
        rename = null;
        restorePosition = null;
        lines = List.of();
        information.clear();
        title = null;
        layout = editor.layout();
        selection = editor.selection();
        group = editor.groupId();
        registered = HudLayers.ids();
        origin = origin();
        measured = measured();
        if (page == Page.DETAILS && selection.size() != 1 || page == Page.ALIGN && selection.size() < 2
                || page == Page.RESET && !editor.adjustable() && !editor.canResetSelected()
                || page == Page.POSITION && (!editor.adjustable() || selection.size() != 1)
                || (page == Page.FOLLOW || page == Page.TARGET) && editor.linkSources().isEmpty()
                || page == Page.FOLLOWERS && editor.followers().isEmpty()) {
            page = Page.BASIC;
            index = -1;
        }
        left = (width - panelWidth) / 2;
        top = 6;
        switch (page) {
            case BASIC -> buildBasic();
            case LIST, TARGET, FOLLOWERS -> buildList();
            case FOLLOW -> buildFollow();
            case RENAME -> buildRename();
            case EXIT -> buildExit();
            case TOOLS -> buildTools();
            case DETAILS -> buildDetails();
            case CAPTURE -> buildCapture();
            case ALIGN -> buildAlignment();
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
        int adjustable = editor.adjustableSelection().size();
        if (adjustable > 0 && adjustable != selection.size()) {
            return text(editor.relative() ? "relative_adjustable" : "adjustable", adjustable);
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
        if (selection.size() == 1) {
            toolbar.add(new Action(text("details"), () -> open(Page.DETAILS), true));
        } else if (selection.size() > 1) {
            toolbar.add(new Action(text("align"), () -> open(Page.ALIGN), !editor.adjustableSelection().isEmpty()));
        }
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
            information.add(text(selection.stream().allMatch(editor::locked) ? "locked" : "fixed", selectionName()));
        }
        if (origin != null) {
            boolean pending = origin == HudLayers.Origin.UNKNOWN && slider != null && layout.rule(editor.primary()).link() == Link.NONE;
            information.add(text(pending ? "origin.pending" : "origin." + origin.name().toLowerCase(Locale.ROOT)));
        }
        if (selection.size() == 1 && !editingGroup && (editor.following(editor.primary()) || HudRule.initial(editor.primary()).link() != Link.NONE)) {
            Component status = followStatus();
            if (height < 320 && origin != null) {
                Component combined = information.getLast().copy().append("  ·  ").append(status);
                if (font.width(combined) <= panelWidth) {
                    information.removeLast();
                    status = combined;
                }
            }
            information.add(status);
        }
        bottom += information.size() * 13;
        if (!selection.isEmpty()) {
            buildRelations();
        }
        if (selection.isEmpty() && !editingGroup) {
            buttons(List.of(new Action(text("capture"), () -> open(Page.CAPTURE), true),
                    new Action(Component.translatable("shatter.profiles.title"), () -> requestTools(-1), true)));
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

    private Component followStatus() {
        return followStatus(layout.rule(editor.primary()));
    }

    private Component followStatus(HudRule rule) {
        if (rule.link() == Link.NONE) {
            return text("follow_none");
        }
        return text(editor.available(rule.parent()) ? "follow_status" : "follow_missing", mode(rule.link()), name(rule.parent()));
    }

    private void buildRelations() {
        boolean single = selection.size() == 1;
        if (editor.editingGroup() && !single) {
            return;
        }
        if (!editor.editingGroup()) {
            List<String> sources = editor.linkSources();
            boolean linked = selection.stream().anyMatch(editor::following);
            Button follow = button(left, bottom, single ? half : panelWidth, text(linked ? "change_follow" : "follow"), () -> open(Page.FOLLOW));
            follow.active = sources.stream().anyMatch(editor::following) || editor.canRestoreBinding()
                    || measured && (single ? !sources.isEmpty() : sources.size() > 1);
            if (!measured && !follow.active) {
                follow.setTooltip(Tooltip.create(text("unmeasured")));
            }
        }
        if (single) {
            List<String> followers = editor.followers();
            int width = editor.editingGroup() ? panelWidth : half;
            Button count = button(left + panelWidth - width, bottom, width, text("followers", followers.size()), () -> open(Page.FOLLOWERS));
            count.active = !followers.isEmpty();
            if (count.active) {
                List<Component> names = new ArrayList<>();
                int limit = Math.clamp((height - 44) / 22, 1, 12);
                for (String id : followers.subList(0, Math.min(followers.size(), limit))) {
                    names.add(follower(name(id), layout.rule(id)));
                }
                if (followers.size() > limit) {
                    names.add(text("followers_more", followers.size() - limit));
                }
                count.setTooltip(Tooltip.create(CommonComponents.joinLines(names)));
            }
        }
        bottom += 24;
    }

    private List<Action> actions() {
        List<Action> actions = new ArrayList<>();
        if (editor.editingGroup()) {
            actions.add(new Action(text("ungroup"), editor::ungroup, true));
        }
        if (selection.isEmpty() || selection.stream().allMatch(editor::locked)) {
            return actions;
        }
        if (selection.size() == 1 && editor.adjustable()) {
            actions.add(new Action(text("locate"), () -> open(Page.POSITION), true));
            if (HudLayout.isGroup(editor.primary())) {
                actions.add(new Action(text("edit_group"), editor::enterGroup, true));
            }
        } else if (!editor.editingGroup()) {
            List<String> sources = editor.linkSources();
            if (sources.size() > 1 && sources.stream().noneMatch(id -> HudLayout.isGroup(id) || layout.rule(id).link() == Link.FULL)) {
                actions.add(new Action(text("group"), editor::group, measured));
            }
        }
        actions.add(new Action(text("reset"), () -> open(Page.RESET),
                editor.canResetSelected() || editor.canResetPosition() || editor.canResetScale()));
        if (editor.space().outside(layout, editor.movable())) {
            actions.add(new Action(text("recover"), editor::recover, true));
        }
        return actions;
    }

    private void buildFollow() {
        List<String> sources = editor.linkSources();
        boolean single = selection.size() == 1;
        title = text("follow_title", single ? selectionName() : text("unlocked", sources.size()));
        if (single) {
            information.add(followStatus());
        }
        boolean linked = sources.stream().anyMatch(editor::following);
        boolean restore = editor.canRestoreBinding();
        top = Math.max(6, (height - 68 - (linked || restore ? 24 : 0) - information.size() * 13) / 2);
        int row = top + 20 + information.size() * 13;
        modeButton(left, row, Link.FOLLOW);
        modeButton(left + half + 4, row, Link.FULL);
        row += 24;
        if (linked) {
            button(left, row, restore ? half : panelWidth, text("unfollow"), () -> applyAndReturn(editor::detachSelf));
        }
        if (restore) {
            int width = linked ? half : panelWidth;
            button(left + panelWidth - width, row, width, text("restore_binding"), () -> applyAndReturn(editor::restoreBinding))
                    .setTooltip(Tooltip.create(followStatus(HudRule.initial(editor.primary()))));
        }
        if (linked || restore) {
            row += 24;
        }
        button(left, row, panelWidth, CommonComponents.GUI_BACK, this::back);
        bottom = row + 20;
    }

    private void modeButton(int x, int y, Link link) {
        Button button = button(x, y, half, mode(link), () -> {
            targetMode = link;
            open(Page.TARGET);
        });
        button.active = !editor.relativeTargets(link).isEmpty();
        button.setTooltip(Tooltip.create(text(!measured ? "unmeasured" : link == Link.FULL ? "follow_full_hint" : "follow_position_hint")));
    }

    private void buildList() {
        boolean options = page == Page.LIST && !editor.editingGroup();
        title = switch (page) {
            case TARGET -> text(selection.size() == 1 ? "follow_target" : "follow_target_selected", mode(targetMode));
            case FOLLOWERS -> text("followers_title", name(editor.primary()));
            default -> text(editor.editingGroup() ? "members" : "elements");
        };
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
        if (page == Page.FOLLOWERS) {
            int count = editor.detachableFollowers().size();
            Button detach = button(left, row, half, text("unfollow_children", count), () -> applyAndReturn(editor::detachFollowers));
            detach.active = count > 0;
            detach.setTooltip(Tooltip.create(text("unfollow_children_hint")));
            button(left + half + 4, row, half, CommonComponents.GUI_BACK, this::back);
        } else if (page == Page.TARGET) {
            button(left, row, panelWidth, CommonComponents.GUI_BACK, this::back);
        } else {
            if (options) {
                button(left, row - 24, half, text("view_" + list.view().name().toLowerCase(Locale.ROOT)), () -> {
                    var views = HudPanelList.View.values();
                    list.view(views[(list.view().ordinal() + 1) % views.length]);
                    rebuild();
                });
                button(left + half + 4, row - 24, half, text("global_reset"), () -> open(Page.GLOBAL)).active = !layout.empty();
            }
            button(left, row, half, CommonComponents.GUI_CANCEL, this::back);
            button(left + half + 4, row, half, text("confirm_selection"), () -> {
                list.apply();
                open(Page.BASIC);
            });
        }
        bottom = height;
    }

    private void buildCapture() {
        capturing = HudCapture.active();
        title = text("capture");
        top = Math.max(4, (height - 128) / 2);
        information.add(text("capture_hint"));
        int row = top + 34;
        Component time = duration == 0 ? text("capture_manual") : text("capture_time", duration);
        button(left, row, panelWidth, time, () -> {
            duration = DURATIONS.get((DURATIONS.indexOf(duration) + 1) % DURATIONS.size());
            rebuild();
        }).active = !capturing;
        button(left, row + 24, panelWidth, text(capturing ? "capture_stop" : "capture_start"), () -> {
            if (capturing) {
                HudCapture.stop();
                rebuild();
            } else {
                requestTools(duration);
            }
        });
        button(left, row + 48, half, text("capture_records"), () -> {
            open(Page.LIST);
            list.view(HudPanelList.View.CAPTURE);
            rebuild();
        });
        button(left + half + 4, row + 48, half, text("capture_clear"), () -> {
            HudCapture.clear();
            rebuild();
        }).active = !capturing && !HudCapture.ids().isEmpty();
        button(left, row + 72, panelWidth, CommonComponents.GUI_BACK, this::back);
        bottom = row + 92;
    }

    private void requestTools(int seconds) {
        captureSeconds = seconds;
        if (Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen screen) {
            if (editor.changed() || screen.scaleChanged()) {
                open(Page.TOOLS);
            } else {
                screen.leaveForTools(false, seconds);
            }
        }
    }

    private void buildTools() {
        if (!(Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen screen)) {
            return;
        }
        lines = font.split(text("tools_unsaved"), panelWidth);
        top = (height - lines.size() * 11 - 56) / 2;
        int row = top + lines.size() * 11 + 12;
        button(left, row, half, text("save_layout"), () -> screen.leaveForTools(true, captureSeconds));
        button(left + half + 4, row, half, text("discard_layout").copy().withStyle(ChatFormatting.RED),
                () -> screen.leaveForTools(false, captureSeconds));
        button(left, row + 24, panelWidth, text("keep_editing"), this::back);
        bottom = row + 44;
    }

    private void buildDetails() {
        String id = editor.primary();
        title = name(id);
        information.addAll(HudElementInfo.describe(editor, id));
        top = Math.max(4, (height - 42 - information.size() * 13) / 2);
        int row = top + 20 + information.size() * 13;
        int stride = (panelWidth + 4) / 3;
        button(left, row, stride - 4, text("copy_id"), () -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(id);
            editor.showMessage("id_copied");
        });
        HudRule rule = layout.rule(id);
        button(left + stride, row, stride - 4, text("select_parent"), () -> applyAndReturn(editor::selectParent))
                .active = rule.link() != Link.NONE && editor.available(rule.parent());
        button(left + stride * 2, row, stride - 4, CommonComponents.GUI_BACK, this::back);
        bottom = row + 20;
    }

    private void buildAlignment() {
        title = text("align");
        top = Math.max(4, (height - 183) / 2);
        int row = top + 16;
        List<String> locked = editor.ids().stream().filter(editor::editable).filter(editor::locked).toList();
        if (!locked.contains(referenceId)) {
            referenceId = locked.isEmpty() ? "" : locked.getFirst();
        }
        if (locked.isEmpty() && reference == HudAlignment.Reference.LOCKED) {
            reference = HudAlignment.Reference.SELECTION;
        }
        Component label = text("align.ref_" + reference.name().toLowerCase(Locale.ROOT));
        button(left, row, reference == HudAlignment.Reference.LOCKED ? half : panelWidth, label, () -> {
            var values = HudAlignment.Reference.values();
            reference = values[(reference.ordinal() + 1) % values.length];
            rebuild();
        });
        if (reference == HudAlignment.Reference.LOCKED) {
            button(left + half + 4, row, half, name(referenceId), () -> {
                referenceId = locked.get((locked.indexOf(referenceId) + 1) % locked.size());
                rebuild();
            }).setTooltip(Tooltip.create(Component.literal(referenceId)));
        }
        bottom = row + 24;
        alignmentRow(HudAlignment.Action.LEFT, HudAlignment.Action.CENTER_X, HudAlignment.Action.RIGHT);
        alignmentRow(HudAlignment.Action.TOP, HudAlignment.Action.CENTER_Y, HudAlignment.Action.BOTTOM);
        alignmentRow(HudAlignment.Action.DISTRIBUTE_X, HudAlignment.Action.DISTRIBUTE_Y);
        alignmentRow(HudAlignment.Action.MATCH_WIDTH, HudAlignment.Action.MATCH_HEIGHT);
        int stride = (panelWidth + 4) / 3;
        gap = new EditBox(font, left + 1, bottom + 1, stride - 6, 18, text("align.spacing"));
        gap.setMaxLength(8);
        gap.setFilter(value -> value.matches("[0-9]*[.]?[0-9]*"));
        gap.setValue(spacing);
        gap.setTooltip(Tooltip.create(text("align.spacing")));
        widgets.add(gap);
        alignmentButton(HudAlignment.Action.GAP_X, 1, stride);
        alignmentButton(HudAlignment.Action.GAP_Y, 2, stride);
        bottom += 24;
        button(left, bottom, panelWidth, CommonComponents.GUI_BACK, this::back);
        bottom += 20;
    }

    private void alignmentRow(HudAlignment.Action... actions) {
        int stride = (panelWidth + 4) / actions.length;
        for (int column = 0; column < actions.length; column++) {
            alignmentButton(actions[column], column, stride);
        }
        bottom += 24;
    }

    private void alignmentButton(HudAlignment.Action action, int column, int stride) {
        Component label = text("align." + action.name().toLowerCase(Locale.ROOT));
        button(left + column * stride, bottom, stride - 4, label, () -> {
            try {
                boolean fixed = action == HudAlignment.Action.GAP_X || action == HudAlignment.Action.GAP_Y;
                double distance = fixed ? Double.parseDouble(spacing) : 0;
                editor.arrange(HudAlignment.apply(editor.space(), editor.layout(), editor.selection(), editor.editingGroup(),
                        action, reference, referenceId, distance));
                open(Page.BASIC);
            } catch (NumberFormatException invalid) {
                editor.notify(Component.translatable("shatter.hud.align.error.gap"));
            } catch (IllegalArgumentException invalid) {
                editor.notify(Component.translatable(invalid.getMessage()));
            }
        });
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
        buildOffsets();
        restorePosition = button(left, bottom, half, text("position"), editor::resetPosition);
        restorePosition.active = editor.canResetPosition();
        button(left + half + 4, bottom, half, CommonComponents.GUI_BACK, this::back);
        bottom += 20;
    }

    private void buildOffsets() {
        HudRule rule = editor.positionRule();
        boolean following = rule.link() == Link.FOLLOW;
        String target = editor.primary();
        boolean grid = !editor.editingGroup() && !following;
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
            button(left, row, half, text("reset_all").copy().withStyle(ChatFormatting.RED), () -> applyAndReturn(() -> editor.resetLayout(true)));
            button(left + half + 4, row, half, CommonComponents.GUI_CANCEL, this::back);
        } else if (page == Page.GLOBAL) {
            title = text("global_title");
            button(left, row, panelWidth, text("reset_unlocked"), () -> applyAndReturn(() -> editor.resetLayout(false)))
                    .active = !layout.resetUnlocked().equals(layout);
            button(left, row + 24, panelWidth, text("all"), () -> open(Page.CONFIRM)).active = !layout.empty();
            button(left, row + 52, panelWidth, CommonComponents.GUI_BACK, this::back);
        } else {
            Component targets = selection.size() == 1 ? selectionName() : text("unlocked", selection.stream().filter(id -> !editor.locked(id)).count());
            title = text("reset_title", targets);
            button(left, row, half, text("reset_size"), () -> applyAndReturn(editor::resetScale)).active = editor.canResetScale();
            button(left + half + 4, row, half, text("position"), () -> applyAndReturn(editor::resetPosition)).active = editor.canResetPosition();
            button(left, row + 24, panelWidth, text(selection.size() > 1 ? "reset_selected" : "reset_element"), () -> applyAndReturn(editor::resetSelected))
                    .active = editor.canResetSelected();
            button(left, row + 52, panelWidth, CommonComponents.GUI_BACK, this::back);
        }
        bottom = row + 76;
    }

    private void applyAndReturn(Runnable action) {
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
        if (page == Page.DETAILS) {
            information.clear();
            information.addAll(HudElementInfo.describe(editor, editor.primary()));
        }
        if (!information.isEmpty()) {
            int y = page == Page.BASIC ? (slider == null ? preview : slider).getBottom() + 5 : top + 16;
            for (Component message : information) {
                line(graphics, message, y);
                y += 13;
            }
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
            return focused != null || blocksShortcuts();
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
        if (input == gap) {
            spacing = commit ? value : original;
            input.setValue(spacing);
            return;
        }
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
        return blocksShortcuts();
    }

    private boolean blocksShortcuts() {
        return page == Page.EXIT || page == Page.RENAME || page == Page.TOOLS || page == Page.ALIGN
                || page == Page.CAPTURE || page == Page.DETAILS;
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
