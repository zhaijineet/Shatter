package net.zhaiji.shardui.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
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
import net.zhaiji.shardui.client.hud.HudAlignment;
import net.zhaiji.shardui.client.hud.HudCapture;
import net.zhaiji.shardui.client.hud.HudBox;
import net.zhaiji.shardui.client.hud.HudGroups;
import net.zhaiji.shardui.client.hud.HudLayers;
import net.zhaiji.shardui.client.hud.HudLayout;
import net.zhaiji.shardui.client.hud.HudPlacement;
import net.zhaiji.shardui.client.hud.HudRule;
import net.zhaiji.shardui.client.hud.HudRule.Anchor;
import net.zhaiji.shardui.client.hud.HudRule.Link;
import net.zhaiji.shardui.client.key.KeyMappings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class HudPanel {
    private enum Page { BASIC, LIST, RENAME, FOLLOW, TARGET, FOLLOWERS, POSITION, RESET, GLOBAL, CONFIRM, EXIT,
        TOOLS, DETAILS, ALIGN, REPLACE, UNGROUP, CLEAR_CAPTURE }
    private List<String> pendingRestore = List.of();
    private Button detachFollowers;
    private Button restoreFollowers;
    private record Action(Component label, Runnable perform, boolean enabled, Component hint) {
        Action(Component label, Runnable perform, boolean enabled) {
            this(label, perform, enabled, null);
        }
    }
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
    private Page returnPage;
    private static final List<Integer> DURATIONS = List.of(15, 30, 60, 120, 0);
    private int duration = 30;
    private boolean capturing;
    private String captureTarget = "";
    private int summaryPage;
    private boolean previewingElement;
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
    private ScaleSliderButton opacitySlider;
    private ScaleSliderButton inputSlider;
    private Button preview;
    private Button restorePosition;
    private EditBox search;
    private HudSearchMenu suggestions;
    private EditBox rename;
    private String renameTarget;
    private String renameValue;
    private EditBox horizontal;
    private EditBox vertical;
    private EditBox percentInput;
    private EditBox focused;
    private String original;
    private AbstractWidget pressed;
    private int actionKey = NO_KEY;
    private boolean captured;

    HudPanel(HudEditor editor) {
        this.editor = editor;
        this.list = new HudPanelList(editor, this);
    }

    static Component text(String key, Object... arguments) {
        return Component.translatable("shardui.layout." + key, arguments);
    }

    Component name(String id) {
        return name(id, editor.layout().groupName(id));
    }

    static Component name(String id, String customName) {
        if (HudLayout.isGroup(id)) {
            int start = Math.max(id.indexOf(':'), id.lastIndexOf('/')) + 1;
            return customName.isEmpty() ? text("group_name", id.substring(start)) : Component.literal(customName);
        }
        return Component.translatableWithFallback("shardui.layout.element." + id.replace(':', '.'), HudNames.fallback(id));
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
            case CONFIRM -> resetConfirmation();
            case EXIT -> text("unsaved");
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
        return pressed instanceof ScaleSliderButton;
    }

    List<AbstractWidget> activeWidgets() {
        if (!editor.panelVisible()) {
            return List.of();
        }
        if (draggingSlider()) {
            return List.of(pressed);
        }
        return widgets.stream().filter(AbstractWidget::isActive).toList();
    }

    boolean modal() {
        return page != Page.BASIC;
    }

    boolean movable() {
        return page == Page.BASIC || page == Page.POSITION || page == Page.ALIGN;
    }

    boolean editing() {
        return focused != null || captured || actionKey != NO_KEY;
    }

    private boolean listing() {
        return page == Page.LIST || page == Page.TARGET || page == Page.FOLLOWERS;
    }

    String captureTarget() {
        return captureTarget;
    }

    private void openCapture() {
        captureTarget = editor.primary();
        open(Page.LIST);
    }

    private void open(Page next) {
        if (page == Page.BASIC && next == Page.LIST || next == Page.TARGET || next == Page.FOLLOWERS && page != Page.REPLACE) {
            list.open(next == Page.TARGET ? targetMode : Link.NONE, next == Page.FOLLOWERS);
            if (next == Page.LIST && !editor.editingGroup() && (!captureTarget.isEmpty() || selection.isEmpty() && HudCapture.openResults())) {
                list.view(HudPanelList.View.CAPTURE);
            }
        } else if (next == Page.BASIC) {
            captureTarget = "";
            list.discard();
        }
        if (next == Page.DETAILS || next == Page.CONFIRM || next == Page.REPLACE) {
            returnPage = page;
        }
        if (next == Page.DETAILS) {
            copiedUntil = 0;
        }
        summaryPage = 0;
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
            case CONFIRM, DETAILS, REPLACE -> returnPage;
            case GLOBAL, RENAME, TOOLS, CLEAR_CAPTURE -> Page.LIST;
            case TARGET, FOLLOWERS -> Page.FOLLOW;
            case ALIGN -> selection.size() == 1 ? Page.POSITION : Page.BASIC;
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

    private boolean previewingElement() {
        return selection.size() == 1 && HudLayers.previewing(editor.primary()) && !editor.visible(editor.primary());
    }

    private void refresh() {
        if (!editor.editingInput() && (layout != editor.layout() || !selection.equals(editor.selection()) || !group.equals(editor.groupId())
                || page == Page.LIST && list.view() == HudPanelList.View.CAPTURE && capturing != HudCapture.active()
                || registered != HudLayers.ids() || origin != origin() || measured != measured() || previewingElement != previewingElement())) {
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
        opacitySlider = null;
        inputSlider = null;
        preview = null;
        percentInput = null;
        horizontal = null;
        vertical = null;
        search = null;
        suggestions = null;
        gap = null;
        rename = null;
        restorePosition = null;
        detachFollowers = null;
        restoreFollowers = null;
        lines = List.of();
        information.clear();
        title = null;
        layout = editor.layout();
        selection = editor.selection();
        group = editor.groupId();
        registered = HudLayers.ids();
        origin = origin();
        measured = measured();
        previewingElement = previewingElement();
        if (page == Page.DETAILS && selection.size() != 1 || page == Page.ALIGN && !editor.adjustable()
                || page == Page.RESET && !editor.adjustable() && !editor.canResetSelected()
                || page == Page.POSITION && (!editor.adjustable() || selection.size() != 1)
                || (page == Page.FOLLOW && selection.size() != 1 || page == Page.TARGET) && editor.linkSources().isEmpty()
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
            case REPLACE -> buildReplace();
            case RENAME -> buildRename();
            case EXIT -> buildExit();
            case TOOLS -> buildTools();
            case UNGROUP -> buildUngroup();
            case CLEAR_CAPTURE -> buildClearCapture();
            case DETAILS -> buildDetails();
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
        title = editingGroup ? text("editing_group", name(group)) : editor.profileTitle();
        bottom = top + (title == null ? 0 : 16);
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
            opacitySlider = new ScaleSliderButton(left, bottom, panelWidth, editor.opacityPercent(), editor.modifiers, editor::setOpacity, 1, 100);
            opacitySlider.label(text("opacity"));
            opacitySlider.mixed(editor.mixedOpacity());
            widgets.add(opacitySlider);
            bottom += 24;
        } else if (!selection.isEmpty()) {
            describeRestrictions();
        }
        if (previewingElement) {
            information.add(text("preview_shown"));
        } else if (origin == HudLayers.Origin.UNKNOWN || origin == HudLayers.Origin.FALLBACK) {
            boolean pending = origin == HudLayers.Origin.UNKNOWN && slider != null && layout.rule(editor.primary()).link() == Link.NONE;
            information.add(text(pending ? "origin.pending" : "origin." + origin.name().toLowerCase(Locale.ROOT)));
        }
        if (selection.size() == 1 && !editingGroup && (editor.following(editor.primary()) || layout.detached(editor.primary()))) {
            information.add(followStatus());
        }
        bottom += information.size() * 13;
        buttons(actions());
        if (!editingGroup) {
            buttons(List.of(new Action(CommonComponents.GUI_CANCEL, editor::back, true),
                    new Action(CommonComponents.GUI_DONE, editor::save, true)));
        }
        bottom -= 4;
    }

    record SelectionLocks(int count, boolean direct, String source) {
        static SelectionLocks inspect(HudLayout layout, List<String> selection) {
            int count = 0;
            boolean direct = true;
            String source = "";
            for (String id : selection) {
                String root = layout.root(id);
                if (layout.rule(root).locked()) {
                    direct &= root.equals(id) && layout.rule(id).link() != Link.FULL;
                    source = count == 0 || source.equals(root) ? root : "";
                    count++;
                }
            }
            boolean all = count == selection.size() && count > 0;
            return new SelectionLocks(count, all && direct, all && !direct ? source : "");
        }
    }

    private void describeRestrictions() {
        SelectionLocks locks = SelectionLocks.inspect(layout, selection);
        if (locks.count() > 0 && locks.count() < selection.size()) {
            information.add(text("locked", restrictedName(true, locks.count())));
            information.add(text("fixed", restrictedName(false, selection.size() - locks.count())));
            return;
        }
        information.add(text(locks.count() > 0 ? "locked" : "fixed", selectionName()));
        if (!locks.source().isEmpty() && editor.available(locks.source()) && layout.rule(locks.source()).link() != Link.FULL) {
            information.add(text("inherited_lock", name(locks.source())));
        } else if (locks.direct() && !editor.editingGroup()) {
            information.add(KeyMappings.HUD_LOCK.isUnbound() ? text("unlock_fallback")
                    : text("unlock_hint", KeyMappings.HUD_LOCK.getTranslatedKeyMessage()));
        }
    }

    private Component restrictedName(boolean locked, int count) {
        return count == 1 ? name(selection.stream().filter(id -> layout.locked(id) == locked).findFirst().orElseThrow())
                : text("history.count", count);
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
                Button button = button(left + column * stride, bottom, stride - 4, action.label(), action.perform());
                button.active = action.enabled();
                if (action.hint() != null) {
                    button.setTooltip(Tooltip.create(action.hint()));
                } else if (!button.active && !measured) {
                    button.setTooltip(Tooltip.create(text("unmeasured")));
                }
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

    private List<Action> actions() {
        List<Action> actions = new ArrayList<>();
        if (editor.editingGroup()) {
            actions.add(new Action(text("ungroup"), this::requestUngroup, true));
        }
        if (selection.isEmpty()) {
            return actions;
        }
        if (selection.size() == 1) {
            if (editor.adjustable()) {
                actions.add(new Action(text("locate"), () -> open(Page.POSITION), true));
                if (HudLayout.isGroup(editor.primary())) {
                    actions.add(new Action(text("edit_group"), editor::enterGroup, true));
                }
            }
            int count = editor.followers().size();
            if (count == 0 && editor.linkSources().isEmpty() && layout.rule(editor.primary()).link() == Link.NONE
                    && !layout.detached(editor.primary()) && !HudRelation.inspect(editor, editor.primary(), false).changedDefault()) {
                actions.add(new Action(text("details"), () -> open(Page.DETAILS), true));
            } else {
                Component relations = count == 0 ? text("relations") : text("relations_count", count);
                actions.add(new Action(relations, () -> open(Page.FOLLOW), true));
            }
            if (!editor.editingGroup() && origin == HudLayers.Origin.UNKNOWN && !editor.measured(editor.primary())) {
                actions.add(new Action(text("capture"), this::openCapture, true));
            }
        } else {
            List<String> sources = editor.linkSources();
            if (editor.adjustable()) {
                actions.add(new Action(text("align"), () -> open(Page.ALIGN), measured));
            }
            if (!editor.editingGroup()) {
                Component reason = groupBlocker(sources);
                actions.add(new Action(text("group"), editor::group, reason == null, reason));
            }
            boolean linked = sources.stream().anyMatch(editor::following);
            if (linked || sources.size() > 1) {
                actions.add(new Action(text(linked ? "change_follow" : "follow"), () -> open(Page.FOLLOW), linked || measured));
            }
        }
        switch (editor.selectionReset()) {
            case SIZE -> actions.add(new Action(text("reset_size"), editor::resetScale, true, editor.resetHint(text("reset_size"))));
            case OPACITY -> actions.add(new Action(text("reset_opacity"), () -> editor.setOpacity(100), true, editor.resetHint(text("reset_opacity"))));
            case POSITION -> actions.add(new Action(text("reset_position"), editor::resetPosition, true, editor.resetHint(text("reset_position"))));
            case OPTIONS -> actions.add(new Action(text("reset"), () -> open(Page.RESET), true, editor.resetHint(text("reset_hint"))));
            case NONE -> {}
        }
        if (editor.space().outside(layout, editor.movable())) {
            actions.add(new Action(text("recover"), editor::recover, true));
        }
        return actions;
    }

    private Component groupBlocker(List<String> sources) {
        for (String id : selection) {
            if (HudLayout.isGroup(id)) {
                return text("group_nested", name(id));
            }
            if (layout.rule(id).link() == Link.FULL) {
                return text("group_following", name(id), name(layout.rule(id).parent()));
            }
        }
        if (sources.size() != selection.size()) {
            return text("relation.locked");
        }
        return measured ? null : text("unmeasured");
    }

    private void requestUngroup() {
        if (layout.followers(group).isEmpty()) {
            editor.ungroup();
        } else {
            open(Page.UNGROUP);
        }
    }

    private void buildUngroup() {
        boolean blocked = HudGroups.hasLockedFollower(layout, group);
        title = text(blocked ? "ungroup_locked" : "ungroup_followers", name(group));
        List<Component> entries = new ArrayList<>();
        for (String id : layout.followers(group)) {
            if (!blocked || layout.locked(id)) {
                entries.add(follower(name(id), layout.rule(id)));
            }
        }
        if (!blocked) {
            entries.add(text("ungroup_keep"));
        }
        int row = summary(entries, 20);
        if (blocked) {
            button(left, row, panelWidth, CommonComponents.GUI_BACK, this::back);
        } else {
            button(left, row, half, CommonComponents.GUI_CANCEL, this::back);
            button(left + half + 4, row, half, text("ungroup"), editor::ungroup);
        }
        bottom = row + 20;
    }

    private void buildFollow() {
        List<String> sources = editor.linkSources();
        boolean single = selection.size() == 1;
        title = single ? text("relations_title", selectionName()) : text("follow_title", text("unlocked", sources.size()));
        if (single && !editor.editingGroup() && (editor.following(editor.primary()) || layout.detached(editor.primary()))) {
            information.add(followStatus());
        }
        HudRelation self = single ? HudRelation.inspect(editor, editor.primary(), false) : null;
        List<HudRelation> links = selection.stream().filter(editor::following)
                .map(id -> single ? self : HudRelation.inspect(editor, id, false)).toList();
        boolean linked = !links.isEmpty();
        boolean restore = single && self.changedDefault();
        if (restore) {
            information.add(text("info.initial", followStatus(HudRule.initial(editor.primary()))));
            if (!self.canRestore()) {
                information.add(self.hint(true));
            }
        }
        boolean modes = sources.size() >= (single ? 1 : 2);
        HudRule rule = single ? layout.rule(editor.primary()) : null;
        boolean hasParent = single && rule.link() != Link.NONE && editor.available(rule.parent());
        List<String> followers = editor.followers();
        int navigationCount = (hasParent ? 1 : 0) + (followers.isEmpty() ? 0 : 1);
        int rows = (modes ? 1 : 0) + (linked || restore ? 1 : 0) + (single ? 1 : 0) + (navigationCount == 2 ? 1 : 0);
        top = Math.max(6, (height - 40 - rows * 24 - information.size() * 13) / 2);
        int row = top + 20 + information.size() * 13;
        if (modes) {
            modeButton(left, row, Link.FOLLOW);
            modeButton(left + half + 4, row, Link.FULL);
            row += 24;
        }
        if (linked) {
            List<String> eligible = links.stream().filter(HudRelation::canDetach).map(HudRelation::id).toList();
            Button detach = button(left, row, restore ? half : panelWidth, text("unfollow"),
                    () -> editor.detach(eligible));
            detach.active = !eligible.isEmpty();
            if (!detach.active) {
                detach.setTooltip(Tooltip.create(links.getFirst().hint(false)));
            }
        }
        if (restore) {
            int width = linked ? half : panelWidth;
            Button reset = button(left + panelWidth - width, row, width, text("restore_binding"),
                    () -> requestRestore(List.of(self.id())));
            reset.active = self.canRestore();
            reset.setTooltip(Tooltip.create(self.canRestore() ? followStatus(HudRule.initial(self.id())) : self.hint(true)));
        }
        if (linked || restore) {
            row += 24;
        }
        if (single) {
            if (hasParent) {
                Component label = text(rule.link() == Link.GROUP ? "locate_group" : "select_parent");
                button(left, row, half, label, () -> applyAndReturn(editor::selectParent));
            }
            if (!followers.isEmpty()) {
                int column = hasParent ? left + half + 4 : left;
                Button count = button(column, row, half, text("followers", followers.size()), () -> open(Page.FOLLOWERS));
                List<Component> names = new ArrayList<>();
                int limit = Math.clamp((height - 44) / 22, 1, 12);
                for (String id : followers.subList(0, Math.min(followers.size(), limit))) {
                    names.add(HudRelation.label(layout, editor.primary(), id));
                }
                if (followers.size() > limit) {
                    names.add(text("followers_more", followers.size() - limit));
                }
                count.setTooltip(Tooltip.create(CommonComponents.joinLines(names)));
            }
            if (navigationCount == 2) {
                row += 24;
            }
            int width = navigationCount == 1 ? half : panelWidth;
            button(left + panelWidth - width, row, width, text("details"), () -> open(Page.DETAILS));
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
        boolean recent = options && list.view() == HudPanelList.View.CAPTURE;
        int row = height - 26;
        int searchRow = options ? 48 : 24;
        if (options) {
            int stride = (panelWidth + 4) / 3;
            for (HudPanelList.View view : HudPanelList.View.values()) {
                Component label = text("view_" + view.name().toLowerCase(Locale.ROOT));
                if (view == list.view()) {
                    label = label.copy().withStyle(ChatFormatting.UNDERLINE);
                }
                Button tab = button(left + stride * view.ordinal(), 24, stride - 4, label, () -> {
                    if (view != HudPanelList.View.CAPTURE) {
                        captureTarget = "";
                    }
                    list.view(view);
                    rebuild();
                });
                if (view == HudPanelList.View.CAPTURE) {
                    tab.setTooltip(Tooltip.create(text("capture_hint")));
                }
            }
        }
        list.init(left, searchRow + 32, panelWidth, row - (recent || page == Page.FOLLOWERS ? 30 : 6));
        search = new EditBox(font, left, searchRow, options ? panelWidth - 84 : panelWidth, 20, text("search"));
        search.setMaxLength(net.zhaiji.shardui.client.hud.HudSearch.MAX_LENGTH);
        search.setValue(list.query());
        search.setHint(text("search").copy().withStyle(ChatFormatting.GRAY));
        search.setResponder(list::filter);
        suggestions = new HudSearchMenu(search, list::namespaces);
        widgets.add(search);
        if (options) {
            button(left + panelWidth - 80, searchRow, 80, text(list.advanced() ? "filter_basic" : "filter_all"), () -> {
                list.toggleAdvanced();
                rebuild();
            });
        }
        widgets.add(list);
        if (page == Page.FOLLOWERS) {
            boolean restore = list.hasRestores();
            detachFollowers = button(left, row - 24, restore ? half : panelWidth, Component.empty(), () -> changeFollowers(list.scope(), false));
            if (restore) {
                restoreFollowers = button(left + half + 4, row - 24, half, Component.empty(), () -> changeFollowers(list.scope(), true));
            }
            updateFollowerButtons();
            button(left, row, panelWidth, CommonComponents.GUI_BACK, this::back);
        } else if (page == Page.TARGET) {
            button(left, row, panelWidth, CommonComponents.GUI_BACK, this::back);
        } else {
            if (recent) {
                buildCapture(row - 24);
            }
            int stride = (panelWidth + 4) / (options ? 3 : 2);
            if (options) {
                Button reset = button(left, row, stride - 4, text("global_reset"), () -> {
                    if (list.hasChanges()) {
                        editor.showMessage("capture_list_changes");
                    } else {
                        HudLayout unlocked = layout.resetUnlocked();
                        open(unlocked.equals(layout) || unlocked.equals(layout.resetAll()) ? Page.CONFIRM : Page.GLOBAL);
                    }
                });
                reset.active = !layout.empty();
                reset.setTooltip(Tooltip.create(editor.resetHint(text("reset_layout_hint"))));
            }
            button(left + panelWidth + 4 - 2 * stride, row, stride - 4, CommonComponents.GUI_CANCEL, this::back);
            button(left + panelWidth + 4 - stride, row, stride - 4, text("confirm_selection"), () -> {
                list.apply();
                open(Page.BASIC);
            });
        }
        bottom = height;
    }

    void updateFollowerButtons() {
        if (detachFollowers != null) {
            List<HudRelation> scope = list.scope();
            updateFollowerButton(detachFollowers, scope, false);
            if (restoreFollowers != null) {
                updateFollowerButton(restoreFollowers, scope, true);
            }
        }
    }

    private void updateFollowerButton(Button button, List<HudRelation> scope, boolean restoring) {
        long count = scope.stream().filter(relation -> restoring ? relation.canRestore() : relation.canDetach()).count();
        button.active = count > 0;
        button.setMessage(text(restoring ? "restore_children" : "unfollow_children", list.scopeLabel(), count));
        Component hint = text(restoring ? "restore_children_hint" : "unfollow_children_hint", list.scopeLabel());
        if (!button.active && !scope.isEmpty()) {
            HudRelation blocked = scope.stream().filter(relation -> restoring ? relation.changedDefault()
                    : layout.rule(relation.id()).parent().equals(editor.primary())).findFirst().orElse(scope.getFirst());
            hint = CommonComponents.joinLines(List.of(hint, blocked.hint(restoring)));
        }
        button.setTooltip(Tooltip.create(hint));
    }

    void changeFollowers(List<HudRelation> scope, boolean restoring) {
        List<String> ids = scope.stream().filter(relation -> restoring ? relation.canRestore() : relation.canDetach())
                .map(HudRelation::id).toList();
        if (ids.isEmpty()) {
            if (!scope.isEmpty()) {
                editor.notify(scope.getFirst().hint(restoring));
            }
        } else if (restoring) {
            requestRestore(ids);
        } else {
            editor.detach(ids);
        }
    }

    private void requestRestore(List<String> ids) {
        if (ids.stream().noneMatch(id -> HudRelation.replaces(layout, id))) {
            editor.restoreBindings(ids);
            return;
        }
        pendingRestore = ids;
        open(Page.REPLACE);
    }

    private void buildReplace() {
        List<String> replaced = pendingRestore.stream().filter(id -> HudRelation.replaces(layout, id)).toList();
        title = text("relation.confirm", pendingRestore.size(), replaced.size());
        int limit = Math.clamp((height - 70) / 26, 1, 8);
        for (String id : replaced.subList(0, Math.min(limit, replaced.size()))) {
            information.add(name(id));
            information.add(text("relation.change", followStatus(layout.rule(id)), followStatus(HudRule.initial(id))));
        }
        if (replaced.size() > limit) {
            information.add(text("relation.more", replaced.size() - limit));
        }
        top = Math.max(6, (height - 44 - information.size() * 13) / 2);
        int row = top + 22 + information.size() * 13;
        button(left, row, half, CommonComponents.GUI_CANCEL, this::back);
        button(left + half + 4, row, half, text("restore_binding"), () -> {
            editor.restoreBindings(pendingRestore);
            back();
        });
        bottom = row + 20;
    }

    private void buildCapture(int row) {
        capturing = HudCapture.active();
        int records = HudCapture.ids().size();
        title = !captureTarget.isEmpty() ? text("capture_target", name(captureTarget))
                : capturing ? text("view_capture") : text("capture_count", records);
        if (capturing) {
            button(left, row, panelWidth, text("capture_stop"), () -> {
                HudCapture.stop();
                rebuild();
            });
            return;
        }
        int stride = (panelWidth + 4) / (records > 0 ? 3 : 2);
        Component time = duration == 0 ? text("capture_manual") : text("capture_time", duration);
        button(left, row, stride - 4, time, () -> {
            duration = DURATIONS.get((DURATIONS.indexOf(duration) + 1) % DURATIONS.size());
            rebuild();
        });
        button(left + stride, row, stride - 4, text(records > 0 ? "capture_restart" : "capture_start"), this::startCapture)
                .setTooltip(Tooltip.create(text("capture_hint")));
        if (records > 0) {
            button(left + stride * 2, row, stride - 4, text("capture_clear"), () -> open(Page.CLEAR_CAPTURE));
        }
    }

    private void startCapture() {
        if (list.hasChanges()) {
            editor.showMessage("capture_list_changes");
        } else if (Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen screen) {
            if (editor.changed() || screen.scaleChanged() || !HudCapture.ids().isEmpty()) {
                open(Page.TOOLS);
            } else {
                screen.leaveForTools(false, duration);
            }
        }
    }

    private void buildTools() {
        if (!(Minecraft.getInstance().screen instanceof ScaleAdjustmentScreen screen)) {
            return;
        }
        boolean both = editor.changed() && screen.scaleChanged();
        int records = HudCapture.ids().size();
        List<Component> entries = new ArrayList<>();
        if (records > 0) {
            entries.add(text("capture_replace", records).copy().withStyle(ChatFormatting.YELLOW));
        }
        if (editor.changed()) {
            entries.add(text("capture_layout", editor.profileName()));
        }
        entries.addAll(screen.scaleChanges());
        if (!editor.changed() && !screen.scaleChanged()) {
            title = text("capture_restart");
            int row = summary(entries, 20);
            button(left, row, half, CommonComponents.GUI_CANCEL, this::back);
            button(left + half + 4, row, half, title, () -> screen.leaveForTools(false, duration));
            bottom = row + 20;
            return;
        }
        title = text(both ? "tools_unsaved" : editor.changed() ? "capture_layout_unsaved" : "capture_scale_unsaved");
        int row = summary(entries, both ? 68 : 44);
        button(left, row, half, text("save_layout"), () -> screen.leaveForTools(true, duration));
        button(left + half + 4, row, half, text("discard_layout").copy().withStyle(ChatFormatting.RED),
                () -> screen.leaveForTools(false, duration));
        if (both) {
            row += 24;
            button(left, row, panelWidth, text("capture_layout_only"), () -> screen.captureWithLayoutOnly(duration));
        }
        button(left, row + 24, panelWidth, text("keep_editing"), this::back);
        bottom = row + 44;
    }

    private void buildClearCapture() {
        title = text("capture_clear_confirm", HudCapture.ids().size());
        int row = summary(List.of(), 20);
        button(left, row, half, CommonComponents.GUI_CANCEL, this::back);
        button(left + half + 4, row, half, text("capture_clear").copy().withStyle(ChatFormatting.RED), () -> {
            HudCapture.clear();
            back();
        });
        bottom = row + 20;
    }

    private int summary(List<Component> entries, int controls) {
        int capacity = Math.max(1, (height - controls - 36) / 13);
        boolean paged = entries.size() > capacity;
        if (paged) {
            capacity = Math.max(1, capacity - 2);
        }
        int pages = Math.max(1, Math.ceilDiv(entries.size(), capacity));
        summaryPage = Math.clamp(summaryPage, 0, pages - 1);
        int start = summaryPage * capacity;
        information.addAll(entries.subList(start, Math.min(start + capacity, entries.size())));
        int rows = Math.min(capacity, entries.size()) * 13;
        top = (height - controls - 24 - rows - (paged ? 24 : 0)) / 2;
        int row = top + rows + 24;
        if (paged) {
            button(left, row, half, Component.translatable("spectatorMenu.previous_page"), () -> {
                summaryPage--;
                rebuild();
            }).active = summaryPage > 0;
            button(left + half + 4, row, half, Component.translatable("spectatorMenu.next_page"), () -> {
                summaryPage++;
                rebuild();
            }).active = summaryPage + 1 < pages;
            row += 24;
        }
        return row;
    }

    private Button copyId;
    private long copiedUntil;

    private List<Component> details() {
        return HudElementInfo.describe(editor, editor.primary());
    }

    private void refreshDetails() {
        if (copiedUntil != 0 && Util.getMillis() >= copiedUntil) {
            copiedUntil = 0;
            copyId.setMessage(text("copy_id"));
        }
        List<Component> details = details();
        if (details.size() != information.size()) {
            rebuild();
        } else {
            information.clear();
            information.addAll(details);
        }
    }

    private void buildDetails() {
        String id = editor.primary();
        title = name(id);
        information.addAll(details());
        top = Math.max(4, (height - 40 - information.size() * 13) / 2);
        int row = top + 20 + information.size() * 13;
        copyId = button(left, row, half, text(copiedUntil == 0 ? "copy_id" : "id_copied"), () -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(id);
            copiedUntil = Util.getMillis() + 1500;
            copyId.setMessage(text("id_copied"));
        });
        button(left + half + 4, row, half, CommonComponents.GUI_BACK, this::back);
        bottom = row + 20;
    }

    boolean aligning() {
        return page == Page.ALIGN;
    }

    HudAlignment.Reference alignmentReference() {
        return selection.size() == 1 ? HudAlignment.Reference.SCREEN : reference;
    }

    String alignmentElement() {
        return switch (alignmentReference()) {
            case LOCKED -> referenceId;
            case FIRST -> HudAlignment.firstReference(layout, selection, editor.editingGroup());
            default -> "";
        };
    }

    private void buildAlignment() {
        boolean single = selection.size() == 1;
        if (single) {
            title = text("align.ref_screen");
        } else {
            List<String> locked = editor.ids().stream().filter(editor::editable).filter(editor::locked).filter(editor::measured).toList();
            if (!locked.contains(referenceId)) {
                referenceId = locked.isEmpty() ? "" : locked.getFirst();
            }
            if (locked.isEmpty() && reference == HudAlignment.Reference.LOCKED) {
                reference = HudAlignment.Reference.SELECTION;
            }
            String element = alignmentElement();
            title = reference != HudAlignment.Reference.LOCKED && !editor.primary().equals(element)
                    ? text("align.match_first", name(editor.primary())) : text("count", selection.size());
            int row = top + 16;
            Component label = reference == HudAlignment.Reference.FIRST ? text("align.ref_first", name(element))
                    : text("align.ref_" + reference.name().toLowerCase(Locale.ROOT));
            button(left, row, reference == HudAlignment.Reference.LOCKED ? half : panelWidth, label, () -> {
                var values = HudAlignment.Reference.values();
                reference = values[(reference.ordinal() + 1) % values.length];
                rebuild();
            });
            if (reference == HudAlignment.Reference.LOCKED) {
                Button target = button(left + half + 4, row, half, name(referenceId), () -> {
                    referenceId = locked.get((locked.indexOf(referenceId) + 1) % locked.size());
                    rebuild();
                });
                target.active = locked.size() > 1;
                target.setTooltip(Tooltip.create(Component.literal(referenceId)));
            }
        }
        bottom = top + 16 + (single ? 0 : 24);
        alignmentRow(HudAlignment.Action.LEFT, HudAlignment.Action.CENTER_X, HudAlignment.Action.RIGHT);
        alignmentRow(HudAlignment.Action.TOP, HudAlignment.Action.CENTER_Y, HudAlignment.Action.BOTTOM);
        if (!single) {
            alignmentRow(HudAlignment.Action.DISTRIBUTE_X, HudAlignment.Action.DISTRIBUTE_Y);
            alignmentRow(HudAlignment.Action.MATCH_WIDTH, HudAlignment.Action.MATCH_HEIGHT);
            buildSpacing();
        }
        button(left, bottom, panelWidth, CommonComponents.GUI_BACK, this::back);
        bottom += 20;
    }

    private void buildSpacing() {
        int stride = (panelWidth + 4) / 3;
        int unitWidth = font.width(text("align.unit"));
        gap = new EditBox(font, left + 1, bottom + 1, Math.max(28, stride - unitWidth - 11), 18, text("align.spacing"));
        gap.setMaxLength(8);
        gap.setFilter(value -> value.matches("[0-9]*[.]?[0-9]*"));
        gap.setValue(spacing);
        gap.setTooltip(Tooltip.create(text("align.spacing")));
        widgets.add(gap);
        alignmentButton(HudAlignment.Action.GAP_X, 1, stride);
        alignmentButton(HudAlignment.Action.GAP_Y, 2, stride);
        bottom += 24;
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
        Button control = button(left + column * stride, bottom, stride - 4, label, () -> {
            try {
                boolean fixed = action == HudAlignment.Action.GAP_X || action == HudAlignment.Action.GAP_Y;
                double distance = fixed ? Double.parseDouble(spacing) : 0;
                editor.arrange(HudAlignment.apply(editor.space(), editor.layout(), editor.selection(), editor.editingGroup(),
                        action, alignmentReference(), referenceId, distance));
                back();
            } catch (NumberFormatException invalid) {
                editor.notify(Component.translatable("shardui.hud.align.error.gap"));
            } catch (IllegalArgumentException invalid) {
                editor.notify(Component.translatable(invalid.getMessage()));
            }
        });
        if (alignmentReference() == HudAlignment.Reference.SELECTION && selection.size() == 2
                && (action == HudAlignment.Action.DISTRIBUTE_X || action == HudAlignment.Action.DISTRIBUTE_Y)) {
            control.active = false;
            control.setTooltip(Tooltip.create(text("align.two_elements")));
        }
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
        int formWidth = Math.min(220, panelWidth);
        int formLeft = (width - formWidth) / 2;
        int buttonWidth = (formWidth - 4) / 2;
        top = (height - 64) / 2;
        title = text("rename_group");
        rename = new EditBox(font, formLeft + 1, top + 19, formWidth - 2, 18, title);
        rename.setMaxLength(HudLayout.MAX_GROUP_NAME_LENGTH * 2);
        rename.setFilter(value -> value.codePointCount(0, value.length()) <= HudLayout.MAX_GROUP_NAME_LENGTH);
        rename.setHint(name(renameTarget, "").copy().withStyle(ChatFormatting.GRAY));
        rename.setValue(renameValue);
        rename.setResponder(value -> renameValue = value);
        widgets.add(rename);
        button(formLeft, top + 44, buttonWidth, CommonComponents.GUI_CANCEL, this::back);
        button(formLeft + buttonWidth + 4, top + 44, buttonWidth, CommonComponents.GUI_DONE, this::confirmRename);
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
        if (measured) {
            button(left, bottom, panelWidth, text("align.screen"), () -> open(Page.ALIGN));
            bottom += 24;
        }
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

    private Component resetConfirmation() {
        return text(layout.resetUnlocked().equals(layout.resetAll()) ? "confirm_unlocked" : "confirm");
    }

    private void buildReset() {
        top = Math.max(6, height / 2 - (page == Page.RESET ? 65 : 53));
        int row = top + 22;
        if (page == Page.CONFIRM) {
            lines = font.split(resetConfirmation(), panelWidth);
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
            if (editor.canResetOpacity()) {
                button(left, row + 24, panelWidth, text("reset_opacity"), () -> applyAndReturn(() -> editor.setOpacity(100)));
                row += 24;
            }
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
        if (page == Page.DETAILS && !editing()) {
            refreshDetails();
        }
        if (pressed instanceof ScaleSliderButton active) {
            syncSlider(active);
        } else if (movable()) {
            place();
        } else {
            Screen screen = Minecraft.getInstance().screen;
            if (screen != null) {
                screen.renderBackground(graphics, mouseX, mouseY, partialTick);
            }
        }
        if (page == Page.LIST || page == Page.FOLLOWERS) {
            Component count = text("selection_count", list.count());
            int split = left + panelWidth - font.width(count);
            AbstractWidget.renderScrollingString(graphics, font, title, left, left, top + 2, split - 6, top + 13, 0xFFFFFF);
            graphics.drawString(font, count, split, top + 3, 0xFFFFFF);
        } else if (title != null) {
            line(graphics, title, top + (listing() ? 2 : 0));
        }
        if (!information.isEmpty()) {
            AbstractWidget last = opacitySlider == null ? preview : opacitySlider;
            if (inputSlider != null && inputSlider == opacitySlider) {
                last = percentInput;
            }
            int y = page == Page.BASIC ? last.getBottom() + 5 : top + 16;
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
        if (gap != null) {
            AbstractWidget.renderScrollingString(graphics, font, text("align.unit"), gap.getRight() + 4,
                    gap.getY(), left + (panelWidth + 4) / 3 - 3, gap.getBottom(), 0xFFFFFF);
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
        boolean overMenu = suggestions != null && suggestions.contains(mouseX, mouseY);
        for (AbstractWidget widget : widgets) {
            boolean ignoreMouse = overMenu || draggingSlider() && widget != pressed;
            widget.render(graphics, ignoreMouse ? -1 : mouseX, ignoreMouse ? -1 : mouseY, partialTick);
        }
        if (suggestions != null) {
            suggestions.render(graphics, mouseX, mouseY);
        }
    }

    void renderMessage(GuiGraphics graphics, Component message) {
        int row = listing() ? top + 2 : top > height - bottom ? top - 15 : bottom + 4;
        row = Math.clamp(row, 2, height - 13);
        graphics.fill(left - 2, row - 2, left + panelWidth + 2, row + 12, 0xFF161616);
        AbstractWidget.renderScrollingString(graphics, font, message, left, row, left + panelWidth, row + 11, 0xFFFF80);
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

    private void syncSlider(ScaleSliderButton active) {
        if (active == opacitySlider) {
            active.setPercent(editor.opacityPercent());
            active.mixed(editor.mixedOpacity());
        } else {
            active.setPercent(editor.percent());
        }
    }

    private void enterPercent(ScaleSliderButton active) {
        inputSlider = active;
        percentInput = active.input();
        widgets.set(widgets.indexOf(active), percentInput);
        focus(percentInput);
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        refresh();
        if (captured || actionKey != NO_KEY) {
            return true;
        }
        if (suggestions != null && suggestions.press(mouseX, mouseY, button)) {
            return true;
        }
        AbstractWidget target = at(mouseX, mouseY);
        if (page == Page.LIST && target == list && (button == InputConstants.MOUSE_BUTTON_RIGHT
                || KeyMappings.matches(KeyMappings.HUD_RENAME, InputConstants.Type.MOUSE.getOrCreate(button)))) {
            String id = list.renameTarget(mouseX, mouseY);
            if (id != null) {
                beginRename(id);
            }
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && target instanceof ScaleSliderButton active) {
            if (focused != null) {
                finish(true);
                rebuild();
                return true;
            }
            enterPercent(active);
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            return focused != null || blocksShortcuts();
        }
        if (target != focused && focused != null) {
            boolean typingPercent = focused == percentInput;
            finish(true);
            if (typingPercent) {
                rebuild();
                return true;
            }
        }
        if (focused == null) {
            keyboard.setFocused(target instanceof ScaleSliderButton ? target : null);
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
            if (target instanceof ScaleSliderButton active) {
                editor.beginSlider(active == opacitySlider);
                active.mouseClicked(mouseX, mouseY, button);
                if (active == opacitySlider && editor.mixedOpacity()) {
                    editor.setOpacity(editor.opacityPercent());
                }
            } else if (target instanceof EditBox input) {
                if (input != focused) {
                    focus(input);
                } else {
                    input.mouseClicked(mouseX, mouseY, button);
                }
                if (input == search) {
                    suggestions.open();
                }
            }
        }
        return true;
    }

    boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (suggestions != null && suggestions.release(mouseX, mouseY, button)) {
            return true;
        }
        if (!captured || button != InputConstants.MOUSE_BUTTON_LEFT) {
            return modal();
        }
        captured = false;
        AbstractWidget target = pressed;
        pressed = null;
        if (target instanceof ScaleSliderButton active) {
            active.mouseReleased(mouseX, mouseY, button);
            editor.endControl(true);
            syncSlider(active);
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
                pressed.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            } else if (listing()) {
                list.drag(mouseY);
            }
        }
        return captured || modal();
    }

    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        refresh();
        if (captured || percentInput != null || actionKey != NO_KEY) {
            return true;
        }
        if (suggestions != null && suggestions.scroll(mouseX, mouseY, amount)) {
            return true;
        }
        if (listing()) {
            list.scroll(amount);
        } else if (opacitySlider != null && at(mouseX, mouseY) == opacitySlider) {
            editor.scrollOpacity(amount);
        } else if (slider != null && at(mouseX, mouseY) == slider) {
            editor.scrollSize(amount);
        }
        return blocks(mouseX, mouseY);
    }

    private void focus(EditBox input) {
        focused = input;
        original = input.getValue();
        keyboard.setFocused(input);
        if (input == search) {
            suggestions.open();
        } else {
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
        if (input == percentInput) {
            if (commit && !value.isEmpty() && !original.equals(value)) {
                int percent = inputSlider.inputPercent(input);
                if (inputSlider == opacitySlider) {
                    editor.setOpacity(percent);
                } else {
                    editor.setPercent(percent);
                }
            }
            widgets.set(widgets.indexOf(input), inputSlider);
            percentInput = null;
            keyboard.setFocused(inputSlider);
            inputSlider = null;
            return;
        }
        editor.endControl(commit);
        input.setValue(offset(input == horizontal ? editor.offsetX() : editor.offsetY()));
        restorePosition.active = editor.canResetPosition();
    }

    boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        refresh();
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
            if (focused == search && suggestions.key(keyCode, modifiers)) {
                return true;
            }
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
        if (keyboard.getFocused() instanceof ScaleSliderButton active && (keyCode == InputConstants.KEY_LEFT || keyCode == InputConstants.KEY_RIGHT)) {
            active.keyPressed(keyCode, scanCode, modifiers);
            syncSlider(active);
            return true;
        }
        if (list.isFocused() && page == Page.LIST && KeyMappings.matches(KeyMappings.HUD_RENAME, InputConstants.getKey(keyCode, scanCode), modifiers)) {
            String id = list.renameTarget();
            if (id != null) {
                beginRename(id);
            }
            return true;
        }
        if (list.isFocused() && list.move(keyCode)) {
            return true;
        }
        if (keyboard.navigate(keyCode, modifiers, movable() && !aligning())) {
            if (keyboard.getFocused() instanceof EditBox input) {
                focus(input);
            }
            return true;
        }
        return blocksShortcuts();
    }

    private boolean blocksShortcuts() {
        return page == Page.EXIT || page == Page.RENAME || page == Page.REPLACE || page == Page.TOOLS
                || page == Page.UNGROUP || page == Page.CLEAR_CAPTURE || page == Page.ALIGN || page == Page.DETAILS;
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
            if (list.activate(keyCode)) {
                open(Page.BASIC);
            }
        } else if (keyboard.getFocused() instanceof ScaleSliderButton active) {
            enterPercent(active);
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
            syncSlider((ScaleSliderButton) pressed);
        }
        captured = false;
        pressed = null;
        actionKey = NO_KEY;
        keyboard.setFocused(null);
        list.cancelInteraction();
    }
}
