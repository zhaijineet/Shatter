package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.zhaiji.shatter.Shatter;
import net.zhaiji.shatter.client.hud.HudBox;
import net.zhaiji.shatter.client.hud.HudCapture;
import net.zhaiji.shatter.client.hud.HudLayers;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudRule;
import net.zhaiji.shatter.client.hud.HudRule.Link;
import net.zhaiji.shatter.client.hud.HudSearch;
import net.zhaiji.shatter.client.hud.HudTree;
import net.zhaiji.shatter.client.key.KeyMappings;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static net.zhaiji.shatter.client.screen.HudPanel.text;

final class HudPanelList extends AbstractWidget {
    enum View { MOD, RELATION, CAPTURE }
    private enum Target { ROW, EXPAND, EYE, UNLOCK }
    private static final int TOP = 56;
    private static final int ROW_HEIGHT = 18;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int EYE_WIDTH = 18;
    private static final int EYE_FRAME_SIZE = 15;
    private static final int EYE_SPRITE_WIDTH = 11;
    private static final int EYE_SPRITE_HEIGHT = 9;
    private static final ResourceLocation EYE = ResourceLocation.fromNamespaceAndPath(Shatter.MOD_ID, "eye");
    private static final ResourceLocation EYE_OFF = ResourceLocation.fromNamespaceAndPath(Shatter.MOD_ID, "eye_off");
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/inworld_menu_list_background.png");
    private static final ResourceLocation SCROLLER = ResourceLocation.withDefaultNamespace("widget/scroller");
    private static final ResourceLocation TRACK = ResourceLocation.withDefaultNamespace("widget/scroller_background");
    private final Minecraft minecraft = Minecraft.getInstance();
    private final HudEditor editor;
    private final Map<View, Set<String>> folds = Map.of(View.MOD, new HashSet<>(), View.RELATION, new HashSet<>(), View.CAPTURE, new HashSet<>());
    private View view = View.MOD;
    private final Set<String> checked = new LinkedHashSet<>();
    private final Map<String, Boolean> visibilityChanges = new LinkedHashMap<>();
    private final Map<String, String> nameChanges = new LinkedHashMap<>();
    private final List<Row> rows = new ArrayList<>();
    private List<String> ids = List.of();
    private int footer;
    private int capacity;
    private int first;
    private int cursor;
    private String query = "";
    private HudSearch search = HudSearch.parse("");
    private Link targetMode = Link.NONE;
    private boolean followers;
    private boolean advanced;
    private boolean scrolling;
    private boolean locking;
    private Row pressed;
    private Target pressedTarget;
    private Row hovered;
    private Target hoveredTarget;
    private long tooltipTime;

    HudPanelList(HudEditor editor) {
        super(0, TOP, 0, 0, text("elements"));
        this.editor = editor;
    }

    View view() {
        return this.view;
    }

    void view(View view) {
        this.view = view;
        this.first = 0;
        this.cursor = 0;
        this.refresh();
    }

    private Set<String> collapsed() {
        return this.folds.get(this.view);
    }

    void open(Link targetMode, boolean followers) {
        this.view = View.MOD;
        this.targetMode = targetMode;
        this.followers = followers;
        this.query = "";
        this.search = HudSearch.parse("");
        this.first = 0;
        this.cursor = 0;
        this.discard();
        if (this.selectingElements()) {
            this.checked.addAll(this.editor.selection());
        }
    }

    private boolean selectingElements() {
        return this.targetMode == Link.NONE && !this.followers;
    }

    void discard() {
        this.checked.clear();
        this.visibilityChanges.clear();
        this.nameChanges.clear();
    }

    void discardChangedGroups(HudLayout previous, HudLayout current) {
        // 组合编号会复用，不能等到下一帧或确认时才判断组合是否仍然存在。
        Predicate<String> changed = id -> HudLayout.isGroup(id) && !previous.members(id).equals(current.members(id));
        HudTree.restoreSelection(this.checked, previous, current, this.editor.editingGroup(), this.editor::editable);
        this.visibilityChanges.keySet().removeIf(changed);
        this.nameChanges.keySet().removeIf(changed);
        this.folds.values().forEach(folded -> folded.removeIf(changed));
    }

    void init(int left, int width, int footer) {
        this.footer = footer;
        this.capacity = Math.max(1, (footer - TOP) / ROW_HEIGHT);
        this.setRectangle(width, this.capacity * ROW_HEIGHT, left, TOP);
        this.refresh();
    }

    int count() {
        return this.checked.size();
    }

    void apply() {
        HudLayout layout = this.editor.layout();
        for (var entry : this.visibilityChanges.entrySet()) {
            String id = entry.getKey();
            if (this.editor.editable(id) && layout.explicitlyHidden(id) != entry.getValue()) {
                layout = layout.toggleHidden(List.of(id));
            }
        }
        for (var entry : this.nameChanges.entrySet()) {
            if (this.editor.editable(entry.getKey())) {
                layout = layout.renameGroup(entry.getKey(), entry.getValue());
            }
        }
        this.editor.change(layout);
        this.editor.setSelection(List.copyOf(this.checked));
    }

    String groupName(String id) {
        return this.nameChanges.getOrDefault(id, this.editor.layout().groupName(id));
    }

    void rename(String id, String value) {
        if (HudLayout.isGroup(id) && this.editor.editable(id)) {
            this.nameChanges.put(id, value.strip());
        }
    }

    String renameTarget(double mouseX, double mouseY) {
        return this.renameTarget(this.at(mouseX, mouseY));
    }

    String renameTarget() {
        return this.renameTarget(this.cursor < this.rows.size() ? this.rows.get(this.cursor) : null);
    }

    private String renameTarget(Row row) {
        return row != null && HudLayout.isGroup(row.id) && this.editor.editable(row.id) ? row.id : null;
    }

    private boolean hidden(String id) {
        return this.visibilityChanges.getOrDefault(id, this.editor.layout().explicitlyHidden(id));
    }

    private boolean hiddenByParent(String id) {
        HudLayout layout = this.editor.layout();
        String root = layout.root(id);
        while (!id.equals(root)) {
            id = layout.rule(id).parent();
            if (this.hidden(id)) {
                return true;
            }
        }
        return false;
    }

    private void toggleVisibility(String id) {
        boolean hidden = !this.hidden(id);
        if (hidden == this.editor.layout().explicitlyHidden(id)) {
            this.visibilityChanges.remove(id);
        } else {
            this.visibilityChanges.put(id, hidden);
        }
    }

    String query() {
        return this.query;
    }

    boolean advanced() {
        return this.advanced;
    }

    void toggleAdvanced() {
        this.advanced = !this.advanced;
        this.first = 0;
        this.cursor = 0;
    }

    void filter(String query) {
        this.query = query;
        this.search = HudSearch.parse(query);
        this.first = 0;
        this.cursor = 0;
        this.refresh();
    }

    private static String namespace(String id) {
        int separator = id.indexOf(':');
        return separator < 0 ? id : id.substring(0, separator);
    }

    static String mod(String id) {
        String namespace = namespace(id);
        return ModList.get().getModContainerById(namespace)
                .map(container -> container.getModInfo().getDisplayName()).orElse(namespace);
    }

    private List<String> available() {
        if (this.followers) {
            return this.editor.followers();
        }
        if (this.targetMode != Link.NONE) {
            return this.editor.relativeTargets(this.targetMode);
        }
        if (this.view == View.CAPTURE) {
            List<String> captured = HudCapture.ids();
            return this.advanced ? captured : captured.stream().filter(this.editor::editable).toList();
        }
        if (this.advanced || this.editor.editingGroup()) {
            return this.editor.ids();
        }
        var bounds = HudLayers.bounds();
        return this.editor.ids().stream().filter(this.editor::editable)
                .filter(id -> !this.search.empty() || id.startsWith("minecraft:") || HudLayers.known(id)
                        || HudLayout.isGroup(id) || this.editor.following(id) || bounds.containsKey(id) || this.checked.contains(id)
                        || this.editor.layout().explicitlyHidden(id) || this.visibilityChanges.containsKey(id))
                .toList();
    }

    private void refresh() {
        this.cancelInteraction();
        this.ids = this.available();
        this.checked.removeIf(id -> !this.editor.editable(id));
        this.rows.clear();
        if (this.view == View.RELATION) {
            this.addRelations();
        } else {
            this.addElements();
        }
        this.first = Math.min(this.first, this.maximum());
        this.cursor = Math.clamp(this.cursor, this.first, this.first + this.capacity - 1);
        this.active = !this.rows.isEmpty();
        if (this.cursor >= this.rows.size() || !this.selectable(this.rows.get(this.cursor))) {
            this.cursor = this.first;
            this.seek(1, this.first);
        }
    }

    private void addRelations() {
        HudLayout layout = this.editor.layout();
        List<HudTree.Row> tree = HudTree.rows(layout, this.ids, HudLayers::container, this.editor::available,
                id -> this.search.empty() || this.matches(id, HudPanel.name(id, this.groupName(id))),
                this.search.empty() ? this.collapsed() : Set.of());
        for (HudTree.Row entry : tree) {
            String id = entry.id();
            Component name = HudPanel.name(id, this.groupName(id));
            HudRule rule = layout.rule(id);
            Component label = switch (entry.kind()) {
                case MISSING -> text("tree_missing", id).copy().withStyle(ChatFormatting.RED);
                case CONTAINER -> text("tree_container", name);
                case ELEMENT -> switch (rule.link()) {
                    case GROUP -> text("tree_member", name);
                    case FOLLOW, FULL -> HudPanel.follower(name, rule);
                    case NONE -> name;
                };
            };
            this.rows.add(new Row(entry.key(), label, entry.kind() != HudTree.Kind.ELEMENT, entry.depth(), entry.branch()));
        }
    }

    private void addElements() {
        Map<String, List<Row>> mods = new LinkedHashMap<>();
        for (String id : this.ids) {
            Component name = HudPanel.name(id, this.groupName(id));
            boolean matches = this.matches(id, name);
            if (!this.selectingElements()) {
                if (matches) {
                    Component label = this.followers ? HudPanel.follower(name, this.editor.layout().rule(id)) : name;
                    this.rows.add(new Row(id, label, false));
                }
            } else if (HudLayout.isGroup(id)) {
                this.addGroup(id, name, matches);
            } else if (matches) {
                mods.computeIfAbsent(namespace(id), key -> new ArrayList<>()).add(new Row(id, name, false));
            }
        }
        mods.forEach((namespace, members) -> {
            boolean collapsed = this.search.empty() && this.collapsed().contains(namespace);
            this.rows.add(new Row(namespace, Component.literal(mod(namespace) + " (" + members.size() + ")"), true));
            if (!collapsed) {
                this.rows.addAll(members);
            }
        });
    }

    private Component label(Row row) {
        if (this.view != View.CAPTURE || row.group) {
            return row.label;
        }
        HudBox box = HudCapture.bounds(row.id);
        String size = box == null ? "—" : Math.round(box.width()) + "×" + Math.round(box.height());
        String state = this.hidden(row.id) || this.hiddenByParent(row.id) ? "state.hidden"
                : HudLayers.displayed(row.id) ? "state.live" : HudLayers.previewing(row.id) ? "state.preview" : "state.absent";
        return row.label.copy().append("  " + size + "  ").append(text(state));
    }

    private void addGroup(String id, Component name, boolean matches) {
        if (matches) {
            this.rows.add(new Row(id, name, false));
        }
        if (this.search.empty() && this.collapsed().contains(id)) {
            return;
        }
        for (String member : this.editor.layout().members(id)) {
            if (!this.editor.editable(member)) {
                continue;
            }
            Component label = HudPanel.name(member, "");
            if (this.matches(member, label)) {
                Component context = matches ? label : name.copy().append(" › ").append(label);
                this.rows.add(new Row(member, context, false, 1, false));
            }
        }
    }

    private boolean matches(String id, Component name) {
        if (this.search.empty()) {
            return true;
        }
        HudLayout layout = this.editor.layout();
        boolean hidden = this.hidden(id);
        boolean modified = HudLayout.isGroup(id) || hidden || !layout.rule(id).equals(HudRule.initial(id));
        if (!hidden) {
            hidden = this.hiddenByParent(id);
        }
        return this.search.matches(id, name.getString(), mod(id), layout.locked(id), hidden,
                HudLayout.isGroup(id), modified, this.selectingElements() ? this.checked.contains(this.editor.target(id)) : this.editor.selected(id));
    }

    private boolean selectable(Row row) {
        return row.group ? this.search.empty() : this.followers ? this.editor.available(row.id) : this.editor.editable(row.id);
    }

    private boolean seek(int step, int index) {
        for (; index >= 0 && index < this.rows.size(); index += step) {
            if (this.selectable(this.rows.get(index))) {
                this.cursor = index;
                this.first = Math.clamp(this.first, index - this.capacity + 1, index);
                return true;
            }
        }
        return false;
    }

    boolean move(int keyCode) {
        return switch (keyCode) {
            case InputConstants.KEY_UP -> this.seek(-1, this.cursor - 1);
            case InputConstants.KEY_DOWN -> this.seek(1, this.cursor + 1);
            case InputConstants.KEY_LEFT -> this.expand(false);
            case InputConstants.KEY_RIGHT -> this.expand(true);
            default -> false;
        };
    }

    private int maximum() {
        return Math.max(0, this.rows.size() - this.capacity);
    }

    private int thumbHeight() {
        return Math.max(8, this.height * this.capacity / this.rows.size());
    }

    private Row at(double mouseX, double mouseY) {
        if (mouseX < this.getX() || mouseX >= this.getRight() - SCROLLBAR_WIDTH || mouseY < TOP || mouseY >= this.getBottom()) {
            return null;
        }
        int index = this.first + ((int) mouseY - TOP) / ROW_HEIGHT;
        return index < this.rows.size() ? this.rows.get(index) : null;
    }

    private boolean expandable(Row row) {
        return this.selectingElements() && this.search.empty() && row.branch;
    }

    private int indent(Row row) {
        if (this.view == View.RELATION) {
            return Math.min(row.depth * ListArrow.COLUMN_WIDTH, this.width / 3);
        }
        return row.depth * 18;
    }

    private boolean expand(boolean expanded) {
        if (this.cursor >= this.rows.size()) {
            return false;
        }
        Row row = this.rows.get(this.cursor);
        if (!this.expandable(row)) {
            return false;
        }
        if (this.collapsed().contains(row.id) == expanded) {
            this.toggleExpanded(row);
        }
        return true;
    }

    private void toggleExpanded(Row row) {
        if (!this.collapsed().add(row.id)) {
            this.collapsed().remove(row.id);
        }
        this.refresh();
    }

    private Target target(Row row, double mouseX) {
        if (row == null || row.group || !this.selectingElements() || !this.editor.editable(row.id)) {
            return Target.ROW;
        }
        int arrow = this.getX() + this.indent(row);
        if (this.expandable(row) && mouseX >= arrow && mouseX < arrow + 4 + ListArrow.COLUMN_WIDTH) {
            return Target.EXPAND;
        }
        int eye = this.getRight() - SCROLLBAR_WIDTH - EYE_WIDTH;
        if (mouseX >= eye) {
            return Target.EYE;
        }
        if (mouseX >= eye - 15 && KeyMappings.HUD_LOCK.isUnbound() && this.editor.locked(row.id)
                && this.editor.layout().rule(row.id).link() != Link.FULL) {
            return Target.UNLOCK;
        }
        return Target.ROW;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.pressed == null && !this.scrolling && !this.ids.equals(this.available())) {
            this.refresh();
        }
        int screenWidth = graphics.guiWidth();
        Screen.renderMenuBackgroundTexture(graphics, BACKGROUND, 0, TOP - 4, 0, this.first * ROW_HEIGHT, screenWidth, this.footer - TOP + 4);
        Screen.renderMenuBackgroundTexture(graphics, Screen.INWORLD_HEADER_SEPARATOR, 0, TOP - 6, 0, 0, screenWidth, 2);
        Screen.renderMenuBackgroundTexture(graphics, Screen.INWORLD_FOOTER_SEPARATOR, 0, this.footer, 0, 0, screenWidth, 2);
        int left = this.getX();
        int right = this.getRight();
        Row hovered = this.at(mouseX, mouseY);
        Target target = this.target(hovered, mouseX);
        if (this.hovered != hovered || this.hoveredTarget != target) {
            this.hovered = hovered;
            this.hoveredTarget = target;
            this.tooltipTime = Util.getMillis() + 450;
        }
        if (this.rows.isEmpty()) {
            String empty = this.view == View.CAPTURE && this.search.empty() ? "capture_empty" : "empty";
            graphics.drawCenteredString(this.minecraft.font, text(empty), left + this.width / 2, TOP + 8, 0xAAAAAA);
        }
        for (int index = this.first; index < Math.min(this.rows.size(), this.first + this.capacity); index++) {
            Row row = this.rows.get(index);
            int top = TOP + (index - this.first) * ROW_HEIGHT;
            boolean selected = !row.group && this.checked.contains(this.editor.target(row.id));
            boolean editable = !row.group && this.selectable(row);
            boolean locked = editable && this.editor.locked(row.id);
            if (selected) {
                graphics.fill(left, top, right - SCROLLBAR_WIDTH, top + ROW_HEIGHT - 1, row == hovered ? 0x66FFFFFF : 0x50FFFFFF);
                graphics.fill(left, top, left + 2, top + ROW_HEIGHT - 1, 0xFFFFFFFF);
            } else if (row == hovered || row.group) {
                graphics.fill(left, top, right - SCROLLBAR_WIDTH, top + ROW_HEIGHT - 1, row == hovered ? 0x30FFFFFF : 0x24FFFFFF);
            }
            if (this.isFocused() && this.cursor == index) {
                graphics.renderOutline(left, top, this.width - SCROLLBAR_WIDTH, ROW_HEIGHT - 1, 0xFFFFFFFF);
            }
            int start = left + 4 + this.indent(row);
            if (this.expandable(row)) {
                ListArrow.draw(graphics, start, top, ROW_HEIGHT, !this.collapsed().contains(row.id));
            }
            if (this.expandable(row) || this.view == View.RELATION) {
                start += ListArrow.COLUMN_WIDTH;
            }
            int end = right - SCROLLBAR_WIDTH - 3;
            if (editable && this.selectingElements()) {
                end -= EYE_WIDTH;
                drawEye(graphics, end + 3, top, this.hidden(row.id) || this.hiddenByParent(row.id), row == hovered && target == Target.EYE);
            }
            int color = row.group ? 0xDDDDDD : !editable ? 0x888888 : this.editor.visible(row.id) ? 0xFFFFFF : 0xBBBBBB;
            if (locked) {
                end -= 12;
                HudCanvas.drawLock(graphics, end + 3, top + 2);
            } else if (!row.group && !editable) {
                Component marker = text("read_only");
                end -= this.minecraft.font.width(marker) + 3;
                graphics.drawString(this.minecraft.font, marker, end + 3, top + 4, 0xAAAAAA);
            }
            AbstractWidget.renderScrollingString(graphics, this.minecraft.font, this.label(row), start, start, top, end, top + ROW_HEIGHT, color);
        }
        if (this.maximum() > 0) {
            int thumb = this.thumbHeight();
            int top = TOP + (this.height - thumb) * this.first / this.maximum();
            graphics.blitSprite(TRACK, right - SCROLLBAR_WIDTH, TOP, SCROLLBAR_WIDTH, this.height);
            graphics.blitSprite(SCROLLER, right - SCROLLBAR_WIDTH, top, SCROLLBAR_WIDTH, thumb);
        }
        if (hovered != null && !hovered.group && this.minecraft.screen != null && Util.getMillis() >= this.tooltipTime) {
            if (target == Target.EYE) {
                Component message = this.hiddenByParent(hovered.id) ? text("parent_hidden") : text(this.hidden(hovered.id) ? "show" : "hide");
                this.minecraft.screen.setTooltipForNextRenderPass(message);
                return;
            }
            List<Component> details = new ArrayList<>();
            HudLayout layout = this.editor.layout();
            HudRule rule = layout.rule(hovered.id);
            String root = layout.root(hovered.id);
            if (this.followers) {
                details.add(text("followers_hint"));
            } else if (this.editor.following(hovered.id)) {
                String status = this.editor.available(rule.parent()) ? "follow_status" : "follow_missing";
                details.add(text(status, HudPanel.mode(rule.link()), HudPanel.name(rule.parent(), this.groupName(rule.parent()))));
            } else if (!root.equals(hovered.id) && !this.editor.editingGroup()) {
                details.add(text("shared", HudPanel.name(root, this.groupName(root))));
            }
            if (this.selectingElements() && HudLayout.isGroup(hovered.id)) {
                details.add(text("rename_hint"));
            }
            if (this.selectingElements() && !this.editor.editingGroup() && this.editor.editable(hovered.id)) {
                if (rule.link() == Link.FULL) {
                    if (!root.equals(hovered.id) && this.editor.available(root)) {
                        details.add(text("inherited_lock", HudPanel.name(root, this.groupName(root))));
                    }
                } else if (!KeyMappings.HUD_LOCK.isUnbound()) {
                    details.add(text(this.editor.locked(hovered.id) ? "unlock_hint" : "lock_hint", KeyMappings.HUD_LOCK.getTranslatedKeyMessage()));
                } else if (this.editor.locked(hovered.id)) {
                    details.add(text("unlock_fallback"));
                }
            }
            if (this.minecraft.options.advancedItemTooltips) {
                details.add(Component.literal(hovered.id).withStyle(ChatFormatting.DARK_GRAY));
            }
            if (!details.isEmpty()) {
                this.minecraft.screen.setTooltipForNextRenderPass(CommonComponents.joinLines(details));
            }
        }
    }

    private static void drawEye(GuiGraphics graphics, int left, int top, boolean hidden, boolean hovered) {
        int frameLeft = left + (EYE_WIDTH - EYE_FRAME_SIZE) / 2;
        int frameTop = top + (ROW_HEIGHT - EYE_FRAME_SIZE) / 2;
        if (hovered) {
            graphics.renderOutline(frameLeft, frameTop, EYE_FRAME_SIZE, EYE_FRAME_SIZE, 0xFFFFFFFF);
        }
        graphics.blitSprite(hidden ? EYE_OFF : EYE, frameLeft + (EYE_FRAME_SIZE - EYE_SPRITE_WIDTH) / 2,
                frameTop + (EYE_FRAME_SIZE - EYE_SPRITE_HEIGHT) / 2, EYE_SPRITE_WIDTH, EYE_SPRITE_HEIGHT);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {
        Row row = this.hovered;
        if (this.isFocused() || row == null) {
            if (this.cursor >= this.rows.size()) {
                return;
            }
            row = this.rows.get(this.cursor);
        }
        Component label = this.label(row);
        if (!row.group && this.editor.locked(row.id)) {
            label = text("locked", label);
        }
        narration.add(NarratedElementType.TITLE, label);
        if (this.followers) {
            narration.add(NarratedElementType.USAGE, text("followers_hint"));
        } else if (this.expandable(row)) {
            narration.add(NarratedElementType.USAGE, ScaleLabels.text(this.collapsed().contains(row.id) ? "expand" : "collapse"));
        }
    }

    void press(double mouseX, double mouseY) {
        this.scrolling = this.maximum() > 0 && mouseX >= this.getRight() - SCROLLBAR_WIDTH && mouseX < this.getRight()
                && mouseY >= TOP && mouseY < this.getBottom();
        this.pressed = this.at(mouseX, mouseY);
        this.pressedTarget = this.target(this.pressed, mouseX);
        this.locking = this.editor.modifiers.lock();
        this.drag(mouseY);
    }

    void drag(double mouseY) {
        if (this.scrolling) {
            int thumb = this.thumbHeight();
            double fraction = (mouseY - TOP - thumb / 2.0) / (this.height - thumb);
            this.first = Math.clamp(Math.round(fraction * this.maximum()), 0, this.maximum());
            this.cursor = this.first;
        }
    }

    void scroll(double amount) {
        this.first = Math.clamp(this.first - (int) Math.signum(amount), 0, this.maximum());
        this.cursor = Math.clamp(this.cursor, this.first, this.first + this.capacity - 1);
    }

    boolean release(double mouseX, double mouseY) {
        Row row = this.pressed;
        Target target = this.pressedTarget;
        this.cancelInteraction();
        if (row == null || row != this.at(mouseX, mouseY) || target != this.target(row, mouseX)) {
            return false;
        }
        if (target == Target.EYE) {
            if (this.hiddenByParent(row.id)) {
                return false;
            }
            this.toggleVisibility(row.id);
            if (!this.search.empty()) {
                this.refresh();
            }
            return false;
        }
        this.cursor = this.rows.indexOf(row);
        if (target == Target.EXPAND) {
            this.toggleExpanded(row);
            return false;
        }
        return this.activate(row, this.locking || target == Target.UNLOCK);
    }

    boolean activate() {
        return this.cursor < this.rows.size() && this.activate(this.rows.get(this.cursor), this.editor.modifiers.lock());
    }

    private boolean activate(Row row, boolean lock) {
        if (!this.selectable(row)) {
            return false;
        }
        if (row.group) {
            this.toggleExpanded(row);
        } else if (this.followers) {
            return this.editor.selectFollower(row.id);
        } else if (this.targetMode != Link.NONE) {
            return this.editor.follow(row.id, this.targetMode);
        } else if (lock && !this.editor.editingGroup()) {
            this.editor.toggleLock(row.id);
        } else if (this.view == View.CAPTURE) {
            this.checked.clear();
            this.checked.add(this.editor.target(row.id));
            this.apply();
            return true;
        } else {
            String selection = this.editor.target(row.id);
            if (!this.checked.add(selection)) {
                this.checked.remove(selection);
            }
            if (!this.search.empty()) {
                this.refresh();
            }
        }
        return false;
    }

    void cancelInteraction() {
        this.scrolling = false;
        this.pressed = null;
        this.hovered = null;
    }

    private record Row(String id, Component label, boolean group, int depth, boolean branch) {
        Row(String id, Component label, boolean group) {
            this(id, label, group, 0, group || HudLayout.isGroup(id));
        }
    }
}
