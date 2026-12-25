package net.zhaiji.shardui.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.neoforged.fml.ModList;
import net.zhaiji.shardui.ShardUI;
import net.zhaiji.shardui.client.hud.HudBox;
import net.zhaiji.shardui.client.hud.HudCapture;
import net.zhaiji.shardui.client.hud.HudLayers;
import net.zhaiji.shardui.client.hud.HudLayout;
import net.zhaiji.shardui.client.hud.HudRule;
import net.zhaiji.shardui.client.hud.HudRule.Link;
import net.zhaiji.shardui.client.hud.HudSearch;
import net.zhaiji.shardui.client.hud.HudTree;
import net.zhaiji.shardui.client.key.KeyMappings;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static net.zhaiji.shardui.client.screen.HudPanel.text;

final class HudPanelList extends AbstractWidget {
    enum View { MOD, RELATION, CAPTURE }
    private enum Target { ROW, EXPAND, EYE, LOCK, DETACH, RESTORE }
    private static final int ROW_HEIGHT = 18;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int EYE_WIDTH = 18;
    private static final int EYE_FRAME_SIZE = 15;
    private static final int EYE_SPRITE_WIDTH = 11;
    private static final int EYE_SPRITE_HEIGHT = 9;
    private static final Identifier EYE = Identifier.fromNamespaceAndPath(ShardUI.MOD_ID, "eye");
    private static final Identifier EYE_OFF = Identifier.fromNamespaceAndPath(ShardUI.MOD_ID, "eye_off");
    private static final Identifier LOCK_OFF = Identifier.fromNamespaceAndPath(ShardUI.MOD_ID, "lock_off");
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("textures/gui/inworld_menu_list_background.png");
    private static final Identifier SCROLLER = Identifier.withDefaultNamespace("widget/scroller");
    private static final Identifier TRACK = Identifier.withDefaultNamespace("widget/scroller_background");
    private final Minecraft minecraft = Minecraft.getInstance();
    private final HudEditor editor;
    private final Map<View, Set<String>> folds = Map.of(View.MOD, new HashSet<>(), View.RELATION, new HashSet<>(), View.CAPTURE, new HashSet<>());
    private View view = View.MOD;
    private final Set<String> checked = new LinkedHashSet<>();
    private final Map<String, Boolean> visibilityChanges = new LinkedHashMap<>();
    private final Map<String, Boolean> lockChanges = new LinkedHashMap<>();
    private String lastClick = "";
    private long clickTime;
    private double clickX;
    private double clickY;
    private final Map<String, String> nameChanges = new LinkedHashMap<>();
    private final List<Row> rows = new ArrayList<>();
    private List<String> ids = List.of();
    private int footer;
    private int capacity;
    private int first;
    private int cursor;
    private record Position(String id, int index, int cursorOffset) {}

    private Position beforeSearch;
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

    private final HudPanel panel;
    private final Map<String, HudRelation> relations = new LinkedHashMap<>();

    HudPanelList(HudEditor editor, HudPanel panel) {
        super(0, 0, 0, 0, text("elements"));
        this.editor = editor;
        this.panel = panel;
    }

    List<HudRelation> scope() {
        return this.rows.stream().filter(row -> this.checked.isEmpty() || this.checked.contains(row.id))
                .map(row -> this.relations.get(row.id)).toList();
    }

    Component scopeLabel() {
        return text(!this.checked.isEmpty() ? "scope.selected" : this.search.empty() ? "scope.all" : "scope.results");
    }

    boolean hasRestores() {
        return this.relations.values().stream().anyMatch(HudRelation::changedDefault);
    }

    View view() {
        return this.view;
    }

    void view(View view) {
        if (this.view == view) {
            return;
        }
        this.beforeSearch = null;
        this.view = view;
        this.first = 0;
        this.cursor = 0;
    }

    private Set<String> collapsed() {
        return this.folds.get(this.view);
    }

    void open(Link targetMode, boolean followers) {
        this.view = View.MOD;
        this.targetMode = targetMode;
        this.followers = followers;
        this.beforeSearch = null;
        this.query = "";
        this.search = HudSearch.parse("");
        this.first = 0;
        this.cursor = 0;
        this.discard();
    }

    private boolean selectingElements() {
        return this.targetMode == Link.NONE && !this.followers;
    }

    void discard() {
        this.checked.clear();
        this.visibilityChanges.clear();
        this.lockChanges.clear();
        this.nameChanges.clear();
        this.lastClick = "";
    }

    void discardChangedGroups(HudLayout previous, HudLayout current) {
        // 组合编号会复用，不能等到下一帧或确认时才判断组合是否仍然存在。
        Predicate<String> changed = id -> HudLayout.isGroup(id) && !previous.members(id).equals(current.members(id));
        if (this.selectingElements()) {
            HudTree.restoreSelection(this.checked, previous, current, this.editor.editingGroup(), this.editor::editable);
        }
        this.visibilityChanges.keySet().removeIf(changed);
        this.lockChanges.keySet().removeIf(id -> changed.test(id) || !current.root(id).equals(id));
        this.nameChanges.keySet().removeIf(changed);
        this.folds.values().forEach(folded -> folded.removeIf(changed));
    }

    void init(int left, int top, int width, int footer) {
        this.footer = footer;
        this.capacity = Math.max(1, (footer - top) / ROW_HEIGHT);
        this.setRectangle(width, this.capacity * ROW_HEIGHT, left, top);
        this.refresh();
    }

    boolean hasChanges() {
        HudLayout layout = this.editor.layout();
        return this.visibilityChanges.entrySet().stream().anyMatch(entry -> layout.explicitlyHidden(entry.getKey()) != entry.getValue())
                || this.lockChanges.entrySet().stream().anyMatch(entry -> layout.locked(entry.getKey()) != entry.getValue())
                || this.nameChanges.entrySet().stream().anyMatch(entry -> !entry.getValue().equals(layout.groupName(entry.getKey())));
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
        for (var entry : this.lockChanges.entrySet()) {
            String id = entry.getKey();
            if (this.canLock(id) && layout.locked(id) != entry.getValue()) {
                layout = layout.toggleLock(id);
            }
        }
        this.editor.change(layout);
        if (!this.checked.isEmpty() || !this.lockChanges.isEmpty()) {
            this.editor.setSelection(this.checked.isEmpty() ? this.editor.selection() : List.copyOf(this.checked));
        }
    }

    private boolean canLock(String id) {
        return !this.editor.editingGroup() && this.editor.editable(id) && this.editor.layout().rule(id).link() != Link.FULL
                && this.editor.editable(this.editor.layout().root(id));
    }

    private boolean locked(String id) {
        return this.lockChanges.getOrDefault(this.editor.layout().root(id), this.editor.locked(id));
    }

    private void toggleLock(String id) {
        if (this.canLock(id)) {
            String root = this.editor.layout().root(id);
            boolean locked = !this.locked(root);
            if (locked == this.editor.locked(root)) {
                this.lockChanges.remove(root);
            } else {
                this.lockChanges.put(root, locked);
            }
        }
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
        Row row = this.at(mouseX, mouseY);
        return this.target(row, mouseX) == Target.ROW ? this.renameTarget(row) : null;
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
        return this.hiddenParent(id) != null;
    }

    private String hiddenParent(String id) {
        HudLayout layout = this.editor.layout();
        String root = layout.root(id);
        while (!id.equals(root)) {
            id = layout.rule(id).parent();
            if (this.hidden(id)) {
                return id;
            }
        }
        return null;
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
        if (this.query.equals(query)) {
            return;
        }
        this.query = query;
        HudSearch next = HudSearch.parse(query);
        if (!next.empty()) {
            if (this.search.empty() && !this.rows.isEmpty()) {
                this.beforeSearch = new Position(this.rows.get(this.first).id, this.first, this.cursor - this.first);
            }
            this.first = 0;
            this.cursor = 0;
        }
        this.search = next;
        this.refresh();
    }

    List<String> namespaces() {
        Set<String> names = new LinkedHashSet<>();
        for (String id : this.ids) {
            names.add(namespace(id));
            if (HudLayout.isGroup(id)) {
                this.editor.layout().members(id).stream().map(HudPanelList::namespace).forEach(names::add);
            }
        }
        return names.stream().sorted().toList();
    }

    static String namespace(String id) {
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
        this.relations.clear();
        if (this.followers) {
            for (String id : this.ids) {
                this.relations.put(id, HudRelation.inspect(this.editor, id, true));
            }
            this.checked.retainAll(this.relations.keySet());
        } else {
            this.checked.removeIf(id -> !this.editor.editable(id));
        }
        this.rows.clear();
        if (this.view == View.RELATION) {
            this.addRelations();
        } else {
            this.addElements();
        }
        if (this.beforeSearch != null && this.search.empty()) {
            this.first = this.beforeSearch.index();
            for (int index = 0; index < this.rows.size(); index++) {
                if (this.rows.get(index).id.equals(this.beforeSearch.id())) {
                    this.first = index;
                    break;
                }
            }
            this.cursor = this.first + this.beforeSearch.cursorOffset();
            this.beforeSearch = null;
        }
        this.first = Math.min(this.first, this.maximum());
        this.cursor = Math.clamp(this.cursor, this.first, this.first + this.capacity - 1);
        this.active = !this.rows.isEmpty();
        if (this.cursor >= this.rows.size() || !this.selectable(this.rows.get(this.cursor))) {
            this.cursor = this.first;
            this.seek(1, this.first);
        }
        if (this.followers) {
            this.panel.updateFollowerButtons();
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
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (String id : this.ids) {
            Component name = this.followers ? HudRelation.label(this.editor.layout(), this.editor.primary(), id)
                    : HudPanel.name(id, this.groupName(id));
            boolean matches = this.matches(id, name);
            if (!this.selectingElements() || this.view == View.CAPTURE) {
                if (matches) {
                    this.rows.add(new Row(id, name, false));
                }
            } else if (HudLayout.isGroup(id)) {
                this.addGroup(id, name, matches);
            } else {
                totals.merge(namespace(id), 1, Integer::sum);
                if (matches) {
                    mods.computeIfAbsent(namespace(id), key -> new ArrayList<>()).add(new Row(id, name, false, 1, false));
                }
            }
        }
        mods.forEach((namespace, members) -> {
            boolean collapsed = this.search.empty() && this.collapsed().contains(namespace);
            Component label = ListStyle.counted(Component.literal(mod(namespace)), members.size(), totals.get(namespace));
            this.rows.add(new Row(namespace, label, true));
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
        List<String> members = this.editor.layout().members(id).stream().filter(this.editor::editable).toList();
        List<Row> results = new ArrayList<>();
        for (String member : members) {
            Component label = HudPanel.name(member, "");
            if (this.matches(member, label)) {
                Component context = matches ? label : name.copy().append(" › ").append(label);
                results.add(new Row(member, context, false, matches ? 1 : 0, false));
            }
        }
        if (matches) {
            Component label = ListStyle.counted(name, results.isEmpty() ? members.size() : results.size(), members.size());
            this.rows.add(new Row(id, label, false, 0, !members.isEmpty()));
        }
        if (!this.search.empty() || !this.collapsed().contains(id)) {
            this.rows.addAll(results);
        }
    }

    private boolean matches(String id, Component name) {
        if (this.search.empty()) {
            return true;
        }
        HudLayout layout = this.editor.layout();
        boolean hidden = this.hidden(id);
        HudRule rule = layout.rule(id);
        if (this.lockChanges.containsKey(id)) {
            rule = rule.locked(this.lockChanges.get(id));
        }
        boolean modified = HudLayout.isGroup(id) || hidden || !rule.equals(HudRule.initial(id));
        if (!hidden) {
            hidden = this.hiddenByParent(id);
        }
        return this.search.matches(id, name.getString(), mod(id), this.locked(id), hidden,
                HudLayout.isGroup(id) || rule.link() == Link.GROUP, modified, this.targetMode == Link.NONE ? this.checked.contains(this.selectionId(id)) : this.editor.selected(id));
    }

    private String selectionId(String id) {
        return this.followers ? id : this.editor.target(id);
    }

    private boolean selectable(Row row) {
        return row.group ? this.search.empty() : this.followers || this.editor.editable(row.id);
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
        if (mouseX < this.getX() || mouseX >= this.getRight() - SCROLLBAR_WIDTH || mouseY < this.getY() || mouseY >= this.getBottom()) {
            return null;
        }
        int index = this.first + ((int) mouseY - this.getY()) / ROW_HEIGHT;
        return index < this.rows.size() ? this.rows.get(index) : null;
    }

    private boolean expandable(Row row) {
        return this.selectingElements() && this.search.empty() && row.branch;
    }

    private int indent(Row row) {
        return Math.min(row.depth * ListArrow.COLUMN_WIDTH, this.width / 3);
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
        int right = this.getRight() - SCROLLBAR_WIDTH;
        if (row != null && this.followers && mouseX >= right - 2 * EYE_WIDTH) {
            HudRelation relation = this.relations.get(row.id);
            if (mouseX >= right - EYE_WIDTH) {
                return relation.changedDefault() ? Target.RESTORE : Target.ROW;
            }
            return relation.hasLink() ? Target.DETACH : Target.ROW;
        }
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
        if (mouseX >= eye - EYE_WIDTH && (this.canLock(row.id) || this.locked(row.id))) {
            return Target.LOCK;
        }
        return Target.ROW;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (this.pressed == null && !this.scrolling && !this.ids.equals(this.available())) {
            this.refresh();
        }
        int screenWidth = graphics.guiWidth();
        Screen.extractMenuBackgroundTexture(graphics, BACKGROUND, 0, this.getY() - 4, 0, this.first * ROW_HEIGHT, screenWidth, this.footer - this.getY() + 4);
        graphics.fill(0, this.getY() - 4, screenWidth, this.footer, 0x90000000);
        Screen.extractMenuBackgroundTexture(graphics, Screen.INWORLD_HEADER_SEPARATOR, 0, this.getY() - 6, 0, 0, screenWidth, 2);
        Screen.extractMenuBackgroundTexture(graphics, Screen.INWORLD_FOOTER_SEPARATOR, 0, this.footer, 0, 0, screenWidth, 2);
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
            String empty = this.view == View.CAPTURE && this.search.empty() && HudCapture.ids().isEmpty() ? "capture_empty" : "empty";
            graphics.centeredText(this.minecraft.font, text(empty), left + this.width / 2, this.getY() + 8, 0xFFAAAAAA);
        }
        var renderer = graphics.textRenderer();
        for (int index = this.first; index < Math.min(this.rows.size(), this.first + this.capacity); index++) {
            Row row = this.rows.get(index);
            int top = this.getY() + (index - this.first) * ROW_HEIGHT;
            boolean selected = !row.group && this.checked.contains(this.selectionId(row.id));
            boolean editable = !row.group && (this.followers ? this.editor.available(row.id) : this.selectable(row));
            boolean locked = editable && this.locked(row.id);
            boolean header = row.group || HudLayout.isGroup(row.id) && this.selectingElements() && this.view != View.CAPTURE;
            ListStyle.background(graphics, left, top, right - SCROLLBAR_WIDTH, ROW_HEIGHT - 1, header,
                    row == hovered && (!row.group || this.expandable(row)), selected);
            if (this.isFocused() && this.cursor == index) {
                graphics.outline(left, top, this.width - SCROLLBAR_WIDTH, ROW_HEIGHT - 1, 0xFFFFFFFF);
            }
            int start = left + 4 + this.indent(row);
            if (this.expandable(row)) {
                ListArrow.draw(graphics, start, top, ROW_HEIGHT, !this.collapsed().contains(row.id));
            }
            if (this.search.empty() && this.selectingElements() && this.view != View.CAPTURE) {
                start += ListArrow.COLUMN_WIDTH;
            }
            int end = right - SCROLLBAR_WIDTH - 3;
            boolean inherited = !row.group && this.hiddenByParent(row.id);
            boolean hidden = !row.group && (this.hidden(row.id) || inherited);
            if (editable && this.selectingElements()) {
                end -= EYE_WIDTH;
                drawEye(graphics, end + 3, top, hidden, inherited, row == hovered && target == Target.EYE);
            }
            int color = 0xFFFFFF;
            if (!row.group) {
                if (!editable) {
                    color = 0x666666;
                } else if (hidden || !this.editor.visible(row.id)) {
                    color = 0x888888;
                }
            }
            if (this.followers) {
                HudRelation relation = this.relations.get(row.id);
                end -= 2 * EYE_WIDTH;
                if (relation.hasLink()) {
                    drawAction(graphics, end + 3, top, false, relation.canDetach(), row == hovered && target == Target.DETACH);
                }
                if (relation.changedDefault()) {
                    drawAction(graphics, end + EYE_WIDTH + 3, top, true, relation.canRestore(), row == hovered && target == Target.RESTORE);
                }
            }
            if (editable && this.selectingElements() && this.canLock(row.id)) {
                end -= EYE_WIDTH;
                drawLock(graphics, end + 3, top, locked, row == hovered && target == Target.LOCK);
            } else if (locked) {
                end -= EYE_WIDTH;
                HudCanvas.drawLock(graphics, end + 7, top + 4);
            } else if (!row.group && !editable) {
                Component marker = text("read_only");
                end -= this.minecraft.font.width(marker) + 3;
                graphics.text(this.minecraft.font, marker, end + 3, top + 4, 0xFFAAAAAA);
            }
            if (end > start) {
                Component label = this.label(row);
                renderer.acceptScrolling(color == 0xFFFFFF ? label : label.copy().withColor(color), start, start, end, top, top + ROW_HEIGHT);
            }
        }
        if (this.maximum() > 0) {
            int thumb = this.thumbHeight();
            int top = this.getY() + (this.height - thumb) * this.first / this.maximum();
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, TRACK, right - SCROLLBAR_WIDTH, this.getY(), SCROLLBAR_WIDTH, this.height);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SCROLLER, right - SCROLLBAR_WIDTH, top, SCROLLBAR_WIDTH, thumb);
        }
        if (hovered != null && !hovered.group && this.minecraft.screen != null && Util.getMillis() >= this.tooltipTime) {
            if (target == Target.EYE) {
                String parent = this.hiddenParent(hovered.id);
                Component message = parent == null ? text(this.hidden(hovered.id) ? "show" : "hide")
                        : text("parent_hidden", HudPanel.name(parent, this.groupName(parent)));
                graphics.setTooltipForNextFrame(Tooltip.splitTooltip(minecraft, message), mouseX, mouseY);
                return;
            }
            if (target == Target.RESTORE || target == Target.DETACH) {
                graphics.setTooltipForNextFrame(Tooltip.splitTooltip(minecraft, this.relations.get(hovered.id).hint(target == Target.RESTORE)), mouseX, mouseY);
                return;
            }
            if (target == Target.LOCK && this.canLock(hovered.id)) {
                String root = this.editor.layout().root(hovered.id);
                graphics.setTooltipForNextFrame(Tooltip.splitTooltip(minecraft, text(this.locked(root) ? "unlock" : "lock", HudPanel.name(root, this.groupName(root)))), mouseX, mouseY);
                return;
            }
            List<Component> details = new ArrayList<>();
            HudLayout layout = this.editor.layout();
            HudRule rule = layout.rule(hovered.id);
            String root = layout.root(hovered.id);
            if (this.followers) {
                HudRelation relation = this.relations.get(hovered.id);
                if (relation.changedDefault() && !relation.canRestore()) {
                    details.add(relation.hint(true));
                } else if (!relation.canDetach() && rule.parent().equals(this.editor.primary())) {
                    details.add(relation.hint(false));
                }
                if (this.editor.available(hovered.id)) {
                    details.add(text("followers_hint"));
                }
            } else if (this.editor.following(hovered.id)) {
                String status = this.editor.available(rule.parent()) ? "follow_status" : "follow_missing";
                details.add(text(status, HudPanel.mode(rule.link()), HudPanel.name(rule.parent(), this.groupName(rule.parent()))));
            } else if (!root.equals(hovered.id) && !this.editor.editingGroup()) {
                details.add(text("shared", HudPanel.name(root, this.groupName(root))));
            }
            if (this.selectingElements() && this.renameTarget(hovered) != null && target == Target.ROW) {
                details.add(KeyMappings.HUD_RENAME.isUnbound() ? text("rename_hint")
                        : text("rename_key", KeyMappings.HUD_RENAME.getTranslatedKeyMessage()));
            }
            if (this.selectingElements() && !this.editor.editingGroup() && this.editor.editable(hovered.id)) {
                if (rule.link() == Link.FULL) {
                    if (!root.equals(hovered.id) && this.editor.available(root)) {
                        details.add(text("inherited_lock", HudPanel.name(root, this.groupName(root))));
                    }
                } else if (!KeyMappings.HUD_LOCK.isUnbound()) {
                    details.add(text(this.locked(hovered.id) ? "unlock_hint" : "lock_hint", KeyMappings.HUD_LOCK.getTranslatedKeyMessage()));
                } else if (this.locked(hovered.id)) {
                    details.add(text("unlock_fallback"));
                }
            }
            if (this.minecraft.options.advancedItemTooltips) {
                details.add(Component.literal(hovered.id).withStyle(ChatFormatting.DARK_GRAY));
            }
            if (!details.isEmpty()) {
                graphics.setTooltipForNextFrame(Tooltip.splitTooltip(minecraft, CommonComponents.joinLines(details)), mouseX, mouseY);
            }
        }
    }

    private static void drawAction(GuiGraphicsExtractor graphics, int left, int top, boolean restore, boolean enabled, boolean hovered) {
        int color = enabled ? 0xFFFFFFFF : 0xFF777777;
        if (hovered && enabled) {
            graphics.outline(left + 1, top + 1, 15, 15, color);
        }
        if (restore) {
            graphics.fill(left + 5, top + 5, left + 12, top + 7, color);
            graphics.fill(left + 11, top + 6, left + 13, top + 12, color);
            graphics.fill(left + 6, top + 11, left + 12, top + 13, color);
            graphics.fill(left + 4, top + 5, left + 6, top + 7, color);
            graphics.fill(left + 5, top + 4, left + 7, top + 8, color);
            graphics.fill(left + 6, top + 3, left + 8, top + 9, color);
        } else {
            graphics.fill(left + 4, top + 8, left + 13, top + 10, color);
        }
    }

    private static void drawLock(GuiGraphicsExtractor graphics, int left, int top, boolean locked, boolean hovered) {
        if (hovered) {
            graphics.outline(left + 1, top + 1, 15, 15, 0xFFFFFFFF);
        }
        if (locked) {
            HudCanvas.drawLock(graphics, left + 4, top + 4);
        } else {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, LOCK_OFF, left + 4, top + 4, 9, 10);
        }
    }

    private static void drawEye(GuiGraphicsExtractor graphics, int left, int top, boolean hidden, boolean inherited, boolean hovered) {
        int frameLeft = left + (EYE_WIDTH - EYE_FRAME_SIZE) / 2;
        int frameTop = top + (ROW_HEIGHT - EYE_FRAME_SIZE) / 2;
        if (hovered && !inherited) {
            graphics.outline(frameLeft, frameTop, EYE_FRAME_SIZE, EYE_FRAME_SIZE, 0xFFFFFFFF);
        }
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, hidden ? EYE_OFF : EYE, frameLeft + (EYE_FRAME_SIZE - EYE_SPRITE_WIDTH) / 2,
                frameTop + (EYE_FRAME_SIZE - EYE_SPRITE_HEIGHT) / 2, EYE_SPRITE_WIDTH, EYE_SPRITE_HEIGHT, inherited ? 0xFF888888 : 0xFFFFFFFF);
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
        if (!row.group && this.locked(row.id)) {
            label = text("locked", label);
        }
        if (!row.group && this.checked.contains(this.selectionId(row.id))) {
            label = text("selection_checked", label);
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
                && mouseY >= this.getY() && mouseY < this.getBottom();
        this.pressed = this.at(mouseX, mouseY);
        this.pressedTarget = this.target(this.pressed, mouseX);
        this.locking = this.editor.modifiers.lock();
        this.drag(mouseY);
    }

    void drag(double mouseY) {
        if (this.scrolling) {
            int thumb = this.thumbHeight();
            double fraction = (mouseY - this.getY() - thumb / 2.0) / (this.height - thumb);
            this.first = Math.clamp(Math.round(fraction * this.maximum()), 0, this.maximum());
            this.cursor = this.first;
        }
    }

    void scroll(double amount) {
        this.lastClick = "";
        this.first = Math.clamp(this.first - (int) Math.signum(amount), 0, this.maximum());
        this.cursor = Math.clamp(this.cursor, this.first, this.first + this.capacity - 1);
    }

    boolean release(double mouseX, double mouseY) {
        Row row = this.pressed;
        Target target = this.pressedTarget;
        String previous = this.lastClick;
        this.cancelInteraction();
        if (row == null || row != this.at(mouseX, mouseY) || target != this.target(row, mouseX)) {
            return false;
        }
        this.cursor = this.rows.indexOf(row);
        if (target == Target.RESTORE || target == Target.DETACH) {
            this.panel.changeFollowers(List.of(this.relations.get(row.id)), target == Target.RESTORE);
            return false;
        }
        if (target == Target.EYE) {
            if (!this.hiddenByParent(row.id)) {
                this.toggleVisibility(row.id);
                this.refresh();
            }
            return false;
        }
        if (target == Target.EXPAND) {
            this.toggleExpanded(row);
            return false;
        }
        boolean lock = target == Target.LOCK || this.locking && this.selectingElements() && !this.editor.editingGroup();
        if (lock || row.group || !this.selectable(row) || this.targetMode != Link.NONE) {
            return this.activate(row, lock);
        }
        long now = Util.getMillis();
        if (row.id.equals(previous) && now - this.clickTime <= MouseHandler.DOUBLE_CLICK_THRESHOLD_MS && Math.hypot(mouseX - this.clickX, mouseY - this.clickY) < 4) {
            if (this.followers) {
                return this.editor.selectFollower(row.id);
            }
            this.checked.clear();
            this.checked.add(this.selectionId(row.id));
            this.apply();
            return true;
        }
        this.activate(row, false);
        this.lastClick = row.id;
        this.clickTime = now;
        this.clickX = mouseX;
        this.clickY = mouseY;
        return false;
    }

    boolean activate(int key) {
        this.lastClick = "";
        if (this.cursor >= this.rows.size()) {
            return false;
        }
        Row row = this.rows.get(this.cursor);
        if (this.followers && key != InputConstants.KEY_SPACE) {
            return this.editor.selectFollower(row.id);
        }
        return this.activate(row, this.selectingElements() && !this.editor.editingGroup() && this.editor.modifiers.lock());
    }

    private boolean activate(Row row, boolean lock) {
        if (!this.selectable(row)) {
            return false;
        }
        if (row.group) {
            this.toggleExpanded(row);
        } else if (this.targetMode != Link.NONE) {
            return this.editor.follow(row.id, this.targetMode);
        } else if (lock) {
            this.toggleLock(row.id);
            this.refresh();
        } else {
            String selection = this.selectionId(row.id);
            if (!this.checked.add(selection)) {
                this.checked.remove(selection);
            }
            if (!this.search.empty()) {
                this.refresh();
            } else if (this.followers) {
                this.panel.updateFollowerButtons();
            }
        }
        return false;
    }

    void cancelInteraction() {
        this.lastClick = "";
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
