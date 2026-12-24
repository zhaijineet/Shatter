package net.zhaiji.shardui.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.zhaiji.shardui.client.hud.HudBox;
import net.zhaiji.shardui.client.hud.HudCapture;
import net.zhaiji.shardui.client.hud.HudGroups;
import net.zhaiji.shardui.client.hud.HudHistory;
import net.zhaiji.shardui.client.hud.HudLayers;
import net.zhaiji.shardui.client.hud.HudLayout;
import net.zhaiji.shardui.client.hud.HudProfile;
import net.zhaiji.shardui.client.hud.HudProfiles;
import net.zhaiji.shardui.client.hud.HudRule;
import net.zhaiji.shardui.client.hud.HudRule.Anchor;
import net.zhaiji.shardui.client.hud.HudRule.Link;
import net.zhaiji.shardui.client.hud.HudSpace;
import net.zhaiji.shardui.client.hud.HudTransform;
import net.zhaiji.shardui.client.key.HudModifiers;
import net.zhaiji.shardui.client.key.KeyMappings;
import net.zhaiji.shardui.client.scale.GuiMetrics;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import net.zhaiji.shardui.client.scale.ScaleRules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class HudEditor {
    final HudModifiers modifiers = new HudModifiers();
    private final HudProfile profile;
    private final boolean independent;
    private final HudHistory history;
    private final List<String> selection = new ArrayList<>();
    private final HudPanel panel;
    private final HudCanvas canvas;
    private final Runnable returnToScale;
    private String groupId = "";
    private HudLayout selectionLayout;
    private List<String> registeredLayers = HudLayers.ids();
    private InputConstants.Key hideKey;
    private InputConstants.Key previewKey;
    private double relativeBase;
    private HudSpace sliderSpace;
    private boolean adjustingOpacity;
    private HudLayout controlPreview;
    private long messageUntil;
    private Component message;

    HudEditor(HudProfile profile, boolean independent, Runnable returnToScale) {
        this.profile = profile;
        this.independent = independent;
        this.history = new HudHistory(profile.layout());
        this.returnToScale = returnToScale;
        this.canvas = new HudCanvas(this);
        this.panel = new HudPanel(this);
        String target = HudCapture.takeTarget(profile.id());
        if (!target.isEmpty()) {
            if (HudCapture.ids().contains(target) && editable(target)) {
                setSelection(List.of(target));
            } else {
                notify(HudPanel.text("capture_missed", panel.name(target)));
            }
        }
    }

    HudPanelFocus init(int width, int height) {
        cancelInteraction();
        normalizeSelection();
        selectionChanged();
        return panel.init(width, height);
    }

    Component narrationTitle() {
        return panel.narrationTitle();
    }

    boolean previewing() {
        return previewKey != null;
    }

    boolean panelVisible() {
        return !previewing() && !canvas.dragging();
    }

    HudLayout layout() {
        if (controlPreview != null) {
            return controlPreview;
        }
        return canvas.pending() == null ? history.current() : canvas.pending();
    }

    HudSpace space() {
        GuiMetrics hud = ScaleRuntime.hud(Minecraft.getInstance());
        return new HudSpace(HudLayers.bounds(), hud.width(), hud.height(), groupId);
    }

    boolean editingGroup() {
        return !groupId.isEmpty();
    }

    String groupId() {
        return groupId;
    }

    String target(String id) {
        HudRule rule = layout().rule(id);
        return !editingGroup() && rule.link() == Link.GROUP ? rule.parent() : id;
    }

    List<String> ids() {
        if (editingGroup()) {
            return HudLayers.ids().stream().filter(this::editable).toList();
        }
        return HudLayers.ids().stream().filter(id -> !HudLayers.internal(id)).map(this::target).distinct().toList();
    }

    boolean available(String id) {
        return HudLayout.isGroup(id) ? layout().members(id).stream().anyMatch(HudLayers::editable) : HudLayers.editable(id);
    }

    boolean editable(String id) {
        return available(id) && (!editingGroup() || layout().members(groupId).contains(id));
    }

    boolean visible(String id) {
        return HudLayout.isGroup(id) ? layout().members(id).stream().anyMatch(HudLayers::visible) : HudLayers.visible(id);
    }

    List<HudBox> visibleBoxes() {
        HudSpace space = space();
        HudTransform projection = new HudTransform(HudCanvas.ratio(), 0, 0);
        List<HudBox> boxes = new ArrayList<>();
        for (String id : HudLayers.ids()) {
            if (HudLayers.visible(id)) {
                HudBox box = space.box(layout(), id);
                if (box != null) {
                    boxes.add(box.transform(projection));
                }
            }
        }
        return boxes;
    }

    List<HudBox> selectedBoxes() {
        HudSpace space = space();
        HudTransform projection = new HudTransform(HudCanvas.ratio(), 0, 0);
        List<HudBox> boxes = new ArrayList<>();
        for (String id : selection) {
            HudBox box = space.box(layout(), target(id));
            if (box == null && selection.size() == 1) {
                box = HudCanvas.placeholder(space, layout(), id);
            }
            if (box != null) {
                boxes.add(box.transform(projection));
            }
        }
        if (panel.aligning()) {
            String reference = panel.alignmentElement();
            if (!reference.isEmpty() && !selected(reference)) {
                HudBox box = space.box(layout(), reference);
                if (box != null) {
                    boxes.add(box.transform(projection));
                }
            }
        } else if (!panel.modal()) {
            HudCanvas.addHandles(boxes, space.resizeBounds(layout(), movable()), projection.scale());
        }
        return boxes;
    }

    boolean locked(String id) {
        return layout().locked(id);
    }

    boolean selected(String id) {
        return selection.contains(id);
    }

    List<String> selection() {
        return List.copyOf(selection);
    }

    boolean controls(String root) {
        return selection.stream().anyMatch(id -> target(id).equals(root));
    }

    List<String> adjustableSelection() {
        return selection.stream().filter(this::editable).filter(id -> !locked(id) && layout().rule(id).link() != Link.FULL).toList();
    }

    List<String> movable() {
        List<String> candidates = adjustableSelection();
        if (editingGroup()) {
            return candidates;
        }
        HudLayout layout = layout();
        return candidates.stream().map(id -> layout.adjustmentRoot(id, candidates)).distinct()
                .filter(this::editable).filter(id -> !locked(id)).toList();
    }

    void select(String id, boolean additive) {
        if (!editable(id)) {
            return;
        }
        if (!additive) {
            selection.clear();
        }
        if (!selection.remove(id)) {
            selection.add(id);
        }
        selectionChanged();
    }

    void setSelection(List<String> ids) {
        selection.clear();
        ids.stream().map(this::target).filter(this::editable).distinct().forEach(selection::add);
        selectionChanged();
    }

    private void normalizeSelection() {
        HudLayout current = layout();
        if (editingGroup() && (current.members(groupId).stream().noneMatch(HudLayers::editable) || current.locked(groupId))) {
            groupId = "";
        }
        List<String> normalized = new ArrayList<>();
        for (String id : selection) {
            if (HudLayout.isGroup(id) && current.members(id).isEmpty() && selectionLayout != null) {
                normalized.addAll(selectionLayout.members(id));
            } else {
                normalized.add(target(id));
            }
        }
        if (!normalized.equals(selection) || selection.stream().anyMatch(id -> !editable(id))) {
            setSelection(normalized);
        }
        selectionLayout = current;
    }

    void clear() {
        selection.clear();
        selectionChanged();
    }

    private void selectionChanged() {
        selectionLayout = layout();
        history.separate();
        relativeBase = 0;
        List<String> roots = movable();
        if (roots.size() > 1) {
            HudSpace space = space();
            double first = space.scale(layout(), roots.getFirst());
            if (roots.stream().anyMatch(id -> space.scale(layout(), id) != first)) {
                relativeBase = first;
            }
        }
    }

    String primary() {
        return selection.isEmpty() ? "" : selection.getFirst();
    }

    HudRule positionRule() {
        List<String> roots = movable();
        return roots.isEmpty() ? HudRule.DEFAULT : layout().rule(roots.getFirst());
    }

    double offsetX() {
        return positionRule().offsetX();
    }

    double offsetY() {
        return positionRule().offsetY();
    }

    private double primaryScale() {
        return positionRule().scale() * space().unit(layout());
    }

    int percent() {
        return (int) Math.round(primaryScale() * 100 / (relative() ? relativeBase : 1));
    }

    private void normalizeRelativeBase() {
        if (relative()) {
            // 角柄和历史记录不受相对滑条范围限制，越界后不能让下一格滚轮反向跳回边界。
            double scale = primaryScale();
            if (scale < relativeBase * 0.25 || scale > relativeBase * 4) {
                relativeBase = scale;
            }
        }
    }

    boolean relative() {
        return relativeBase > 0 && selection.size() > 1;
    }

    boolean adjustable() {
        return !movable().isEmpty();
    }

    void change(HudLayout next) {
        if (next != history.current()) {
            HudHistory.ListEdit edit = history.listEdit(next);
            change(next, edit.action(), edit.targets());
        }
    }

    void change(HudLayout next, String action, List<String> targets) {
        change(next, description(action, targets));
    }

    private void change(HudLayout next, Component description) {
        history.change(space().protectLocked(history.current(), next), "", Util.getMillis(), description.getString());
    }

    private Component description(String action, List<String> targets) {
        Component target = targets.size() == 1 ? panel.name(targets.getFirst()) : HudPanel.text("history.count", targets.size());
        String key = action.equals("lock") || action.equals("unlock") ? action : "history." + action;
        return HudPanel.text(key, target);
    }

    Component resetHint(Component description) {
        List<Component> lines = new ArrayList<>();
        lines.add(description);
        if (history.canUndo() && !KeyMappings.UNDO.isUnbound()) {
            lines.add(shortcutHint(KeyMappings.UNDO));
        }
        if (history.canRedo() && !KeyMappings.REDO.isUnbound()) {
            lines.add(shortcutHint(KeyMappings.REDO));
        }
        return CommonComponents.joinLines(lines);
    }

    private static Component shortcutHint(KeyMapping mapping) {
        return HudPanel.text("history.shortcut", Component.translatable(mapping.getName()), mapping.getTranslatedKeyMessage());
    }

    void toggleLock(String id) {
        if (!editingGroup() && editable(id) && layout().rule(id).link() != Link.FULL && editable(layout().root(id))) {
            change(layout().toggleLock(id));
            selectionChanged();
        }
    }

    void previewOffset(boolean horizontal, String value) {
        controlPreview = null;
        if (value.isEmpty() || value.equals("-") || value.equals(".") || value.equals("-.") || !adjustable()) {
            return;
        }
        double offset = Math.clamp(Double.parseDouble(value), -65536.0, 65536.0);
        HudSpace space = space();
        double distance = (offset - (horizontal ? offsetX() : offsetY())) * space.unit(history.current());
        controlPreview = space.move(history.current(), movable(), horizontal ? distance : 0, horizontal ? 0 : distance);
    }

    void setPercent(int percent) {
        List<String> roots = movable();
        if (!roots.isEmpty()) {
            change(resized(space(), roots, percent), "scale", roots);
        }
    }

    private HudLayout resized(HudSpace space, List<String> roots, int percent) {
        HudLayout initial = history.current();
        if (roots.isEmpty()) {
            return initial;
        }
        if (relative()) {
            double target = relativeBase * Math.clamp(percent, 25, 400) / 100;
            return space.resize(initial, roots, target / space.scale(initial, roots.getFirst()));
        }
        return space.resizeToPercent(initial, roots, percent);
    }

    int opacityPercent() {
        return (int) Math.round(layout().rule(adjustableSelection().getFirst()).opacity() * 100);
    }

    boolean mixedOpacity() {
        List<String> targets = adjustableSelection();
        double opacity = layout().rule(targets.getFirst()).opacity();
        return targets.stream().anyMatch(id -> layout().rule(id).opacity() != opacity);
    }

    private HudLayout opacity(int percent, List<String> targets) {
        HudLayout current = history.current();
        Map<String, HudRule> changes = new LinkedHashMap<>();
        for (String id : targets) {
            changes.put(id, current.rule(id).opacity(percent / 100.0));
        }
        return current.update(changes);
    }

    void setOpacity(int percent) {
        List<String> targets = adjustableSelection();
        HudLayout next = opacity(percent, targets);
        if (adjustingOpacity) {
            controlPreview = next;
        } else {
            change(next, "opacity", targets);
        }
    }

    void scrollOpacity(double amount) {
        List<String> targets = adjustableSelection();
        int percent = opacityPercent() + (amount > 0 ? 1 : -1) * modifiers.scaleStep(0);
        history.change(opacity(percent, targets), "opacity", Util.getMillis(), description("opacity", targets).getString());
    }

    boolean canResetOpacity() {
        return adjustableSelection().stream().anyMatch(id -> layout().rule(id).opacity() != 1);
    }

    void beginSlider(boolean opacity) {
        adjustingOpacity = opacity;
        sliderSpace = opacity ? null : space().snapshot();
        controlPreview = history.current();
    }

    void previewPercent(int percent) {
        if (sliderSpace == null) {
            setPercent(percent);
        } else {
            // 每帧从按下时的布局计算，避免往返拖动积累误差。
            controlPreview = resized(sliderSpace, movable(), percent);
        }
    }

    void endControl(boolean commit) {
        if (commit && controlPreview != null) {
            if (adjustingOpacity) {
                change(controlPreview, "opacity", adjustableSelection());
            } else {
                change(controlPreview, sliderSpace == null ? "move" : "scale", movable());
            }
        }
        controlPreview = null;
        sliderSpace = null;
        adjustingOpacity = false;
    }

    void scrollSize(double amount) {
        List<String> roots = movable();
        if (amount != 0 && !roots.isEmpty()) {
            int target = percent() + (amount > 0 ? 1 : -1) * modifiers.scaleStep(0);
            history.change(resized(space(), roots, target), "wheel", Util.getMillis(), description("scale", roots).getString());
        }
    }

    void position(Anchor anchor) {
        if (selection.size() == 1 && adjustable()) {
            change(space().position(layout(), primary(), anchor), "move", selection);
        }
    }

    private HudLayout reset(boolean position, boolean size) {
        HudLayout current = layout();
        if (!editingGroup() && position && size) {
            return current.resetSelected(selection());
        }
        HudSpace space = space();
        Map<String, HudRule> changes = new LinkedHashMap<>();
        for (String id : movable()) {
            HudRule rule = current.rule(id);
            HudRule original = current.original(id);
            if (!editingGroup() && (rule.link() != Link.FOLLOW || original.link() != Link.FOLLOW || !rule.parent().equals(original.parent()))) {
                original = HudRule.DEFAULT;
            }
            if (position) {
                rule = new HudRule(Anchor.NATIVE, original.offsetX(), original.offsetY(), rule.scale(), rule.opacity(), rule.locked(), rule.link(), rule.parent());
            }
            if (size) {
                rule = rule.scale(current.clampScale(id, original.scale()));
            }
            changes.put(id, position && size ? rule.opacity(original.opacity()) : rule);
        }
        HudLayout next = space.apply(current, changes);
        if (position && size) {
            return next.toggleHidden(changes.keySet().stream().filter(current::explicitlyHidden).toList());
        }
        return next;
    }

    enum Reset {
        NONE, SIZE, OPACITY, POSITION, OPTIONS;

        static Reset choose(HudLayout current, HudLayout size, HudLayout position, HudLayout selected) {
            if (size.equals(current) && position.equals(current)) {
                return selected.equals(current) ? NONE : OPTIONS;
            }
            // 完整重置还会改变隐藏、组合或跟随关系时，保留范围选择。
            if (position.equals(current) && size.equals(selected)) {
                return SIZE;
            }
            return size.equals(current) && position.equals(selected) ? POSITION : OPTIONS;
        }
    }

    Reset selectionReset() {
        HudLayout selected = reset(true, true);
        if (canResetOpacity()) {
            return opacity(100, adjustableSelection()).equals(selected) ? Reset.OPACITY : Reset.OPTIONS;
        }
        return Reset.choose(layout(), reset(false, true), reset(true, false), selected);
    }

    boolean canResetPosition() {
        return !reset(true, false).equals(layout());
    }

    boolean canResetScale() {
        return !reset(false, true).equals(layout());
    }

    boolean canResetSelected() {
        return !reset(true, true).equals(layout());
    }

    void resetPosition() {
        change(reset(true, false), "reset_position", movable());
    }

    void resetScale() {
        change(reset(false, true), "reset_size", movable());
        selectionChanged();
    }

    void resetSelected() {
        change(reset(true, true), "reset", selection.stream().filter(id -> !locked(id)).toList());
        selectionChanged();
    }

    void resetLayout(boolean includeLocked) {
        change(includeLocked ? layout().resetAll() : layout().resetUnlocked(),
                HudPanel.text(includeLocked ? "reset_all" : "reset_unlocked"));
        clear();
    }

    void recover() {
        HudSpace space = space();
        List<String> moving = movable();
        HudBox range = space.resizeBounds(layout(), moving);
        if (range != null) {
            HudLayout centered = space.move(layout(), moving, space.width() * 0.5 - range.centerX(), space.height() * 0.5 - range.centerY());
            change(centered, "recover", moving);
        }
    }

    void enterGroup() {
        if (!editingGroup() && selection.size() == 1 && HudLayout.isGroup(primary()) && !locked(primary())) {
            groupId = primary();
            clear();
        }
    }

    void ungroup() {
        if (!editingGroup()) {
            return;
        }
        List<String> members = layout().members(groupId);
        HudLayout next = HudGroups.dissolve(space(), layout(), groupId);
        if (next == layout()) {
            showMessage("unmeasured");
            return;
        }
        change(next, "ungroup", List.of(groupId));
        groupId = "";
        setSelection(members);
    }

    List<String> linkSources() {
        if (editingGroup()) {
            return List.of();
        }
        return selection.stream().filter(this::editable)
                .filter(id -> layout().rule(id).link() != Link.GROUP && !layout().relationLocked(id)).toList();
    }

    boolean measured(String id) {
        if (HudLayout.isGroup(id)) {
            return layout().members(id).stream().anyMatch(HudLayers.bounds()::containsKey);
        }
        return HudLayers.bounds().containsKey(id);
    }

    void group() {
        List<String> sources = linkSources();
        if (sources.size() > 1 && sources.stream().noneMatch(id -> HudLayout.isGroup(id) || layout().rule(id).link() == Link.FULL)) {
            link(sources, sources.getFirst(), Link.GROUP);
        }
    }

    List<String> relativeTargets(Link mode) {
        List<String> sources = linkSources();
        boolean single = selection.size() == 1;
        if (sources.isEmpty() || !single && sources.size() < 2 || !sources.stream().allMatch(this::measured)) {
            return List.of();
        }
        List<String> candidates = single ? ids() : sources;
        return candidates.stream().filter(this::editable).filter(id -> !locked(id)).filter(this::measured)
                .filter(target -> !single || !target.equals(primary()))
                .filter(target -> sources.stream().noneMatch(source -> !source.equals(target)
                        && (mode == Link.FULL && HudLayout.isGroup(source) || layout().follows(target, source))))
                .toList();
    }

    boolean follow(String target, Link mode) {
        if (!relativeTargets(mode).contains(target)) {
            return false;
        }
        return link(linkSources(), target, mode);
    }

    private boolean link(List<String> sources, String target, Link mode) {
        HudSpace space = space();
        boolean missingBounds = !measured(target) || !sources.stream().allMatch(this::measured);
        if (missingBounds || sources.stream().filter(id -> mode == Link.GROUP || !id.equals(target))
                .anyMatch(id -> following(id) && !space.canDetach(layout(), id))) {
            showMessage("unmeasured");
            return false;
        }
        try {
            HudLayout linked = space.link(layout(), sources, target, mode);
            if (!linked.equals(layout())) {
                if (mode == Link.GROUP) {
                    change(linked, "group", sources);
                } else {
                    change(linked, mode == Link.FULL ? "full" : "follow", sources.stream().filter(id -> !id.equals(target)).toList());
                }
                select(mode == Link.GROUP ? layout().root(target) : selection.size() == 1 ? primary() : target, false);
            }
            return true;
        } catch (IllegalArgumentException cycle) {
            showMessage("cycle");
            return false;
        }
    }

    boolean following(String id) {
        Link link = layout().rule(id).link();
        return link == Link.FOLLOW || link == Link.FULL;
    }

    List<String> followers() {
        if (selection.size() != 1) {
            return List.of();
        }
        return layout().relatedFollowers(primary());
    }

    void selectParent() {
        String parent = layout().rule(primary()).parent();
        if (available(parent)) {
            HudRule rule = layout().rule(parent);
            groupId = rule.link() == Link.GROUP && !locked(rule.parent()) ? rule.parent() : "";
            select(target(parent), false);
        }
    }

    void arrange(HudLayout next) {
        change(next, "align", adjustableSelection());
        selectionChanged();
    }

    boolean selectFollower(String id) {
        if (!followers().contains(id) || !available(id)) {
            return false;
        }
        HudRule rule = layout().rule(id);
        groupId = rule.link() == Link.GROUP && !locked(rule.parent()) ? rule.parent() : "";
        select(target(id), false);
        return true;
    }

    void restoreBindings(List<String> ids) {
        HudLayout restored = space().restoreBindings(layout(), ids);
        if (!restored.equals(layout())) {
            change(restored, "restore", ids);
            selectionChanged();
        } else if (!ids.isEmpty()) {
            notify(HudRelation.reason(space().restoreStatus(layout(), ids.getFirst())));
        }
    }

    void detach(List<String> sources) {
        HudSpace space = space();
        HudLayout next = layout();
        for (String id : sources) {
            if (!following(id) || next.relationLocked(id)) {
                continue;
            }
            if (!space.canDetach(next, id)) {
                showMessage("detach_unavailable");
                return;
            }
            next = space.anchor(next, id, Anchor.NATIVE);
            if (next.rule(id).link() != Link.NONE) {
                showMessage("detach_unavailable");
                return;
            }
        }
        change(next, "detach", sources);
        selectionChanged();
    }

    void showMessage(String key) {
        notify(HudPanel.text(key));
    }

    void notify(Component notification) {
        message = notification.copy().withColor(0xFFFF80);
        messageUntil = Util.getMillis() + 2200;
    }

    void preview(InputConstants.Key key) {
        previewKey = key;
    }

    void requestBack() {
        if (editingInput()) {
            cancelInteraction();
        } else if (panel.modal()) {
            panel.back();
        } else {
            back();
        }
    }

    String captureTarget() {
        return panel.captureTarget();
    }

    Component profileName() {
        return HudProfilesScreen.name(profile);
    }

    Component profileTitle() {
        if (independent) {
            return ScaleLabels.text("editing", profileName());
        }
        return HudProfiles.all().size() > 1 ? ScaleLabels.text("hud_profile", profileName()) : null;
    }

    boolean canSaveProfile() {
        return independent || profile.id().equals(HudProfiles.current().id());
    }

    void save() {
        if (changed() && (!canSaveProfile() || !ScaleRules.saveLayout(profile.id(), history.current()))) {
            showMessage("save_failed");
            return;
        }
        returnToScale.run();
    }

    void discard() {
        returnToScale.run();
    }

    boolean changed() {
        return !profile.layout().equals(history.current());
    }

    void back() {
        if (editingGroup()) {
            String group = groupId;
            groupId = "";
            select(group, false);
        } else if (changed()) {
            panel.confirmExit();
        } else {
            discard();
        }
    }

    boolean editingInput() {
        return panel.editing() || canvas.busy() || previewKey != null;
    }

    void cancelInteraction() {
        modifiers.clear();
        hideKey = null;
        previewKey = null;
        endControl(false);
        canvas.cancel();
        panel.cancelInteraction();
        history.separate();
    }

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (registeredLayers != HudLayers.ids()) {
            registeredLayers = HudLayers.ids();
            if (selection.stream().anyMatch(id -> !editable(id)) || editingGroup()) {
                cancelInteraction();
                normalizeSelection();
            }
        }
        if (previewKey != null) {
            return;
        }
        if (panel.movable()) {
            canvas.render(graphics, mouseX, mouseY, panel);
        }
        if (panelVisible()) {
            panel.render(graphics, mouseX, mouseY, partialTick);
        }
        if (message != null && Util.getMillis() < messageUntil && panelVisible()) {
            panel.renderMessage(graphics, message);
        }
    }

    boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(event.button());
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            modifiers.press(key);
            canvas.updateSnap();
        }
        if (previewKey != null || canvas.busy() || panel.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            canvas.start(event.x(), event.y(), modifiers.multiSelect());
        } else if (!panel.editing()) {
            shortcut(key, event.modifiers());
        }
        return true;
    }

    boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (previewKey == null && event.button() == InputConstants.MOUSE_BUTTON_LEFT && canvas.busy()) {
            canvas.drag(event.x(), event.y());
            return true;
        }
        return previewKey != null || panel.mouseDragged(event, dragX, dragY);
    }

    boolean mouseReleased(MouseButtonEvent event) {
        InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(event.button());
        modifiers.release(key);
        canvas.updateSnap();
        if (key.equals(hideKey)) {
            hideKey = null;
            return true;
        }
        if (releasePreview(key)) {
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && canvas.busy()) {
            canvas.finish(event.x(), event.y());
            normalizeRelativeBase();
            return true;
        }
        return panel.mouseReleased(event);
    }

    boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (previewKey != null || canvas.busy() || scrollY == 0 || panel.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        scrollSize(scrollY);
        return true;
    }

    boolean keyPressed(KeyEvent event) {
        InputConstants.Key key = InputConstants.getKey(event);
        modifiers.press(key);
        canvas.updateSnap();
        if (canvas.busy() || previewKey != null) {
            if (event.isEscape()) {
                cancelInteraction();
            }
            return true;
        }
        if (panel.keyPressed(event)) {
            return true;
        }
        if (event.isEscape()) {
            back();
            return true;
        }
        if (KeyMappings.matches(KeyMappings.OPEN_SCALE_SCREEN, key, event.modifiers())) {
            return false;
        }
        return shortcut(key, event.modifiers()) || panel.modal();
    }

    private boolean shortcut(InputConstants.Key key, int modifiers) {
        if (KeyMappings.matches(KeyMappings.PREVIEW, key, modifiers)) {
            preview(key);
        } else if (KeyMappings.matches(KeyMappings.REDO, key, modifiers)) {
            restore(true);
        } else if (KeyMappings.matches(KeyMappings.UNDO, key, modifiers)) {
            restore(false);
        } else if (!panel.modal() && KeyMappings.matches(KeyMappings.HUD_HIDE, key, modifiers)) {
            if (hideKey == null) {
                hideKey = key;
                change(layout().toggleHidden(selection.stream().filter(this::editable).toList()));
            }
        } else if (panel.movable() && adjustable()) {
            int step = this.modifiers.moveStep(modifiers);
            int horizontal = direction(KeyMappings.MOVE_LEFT, KeyMappings.MOVE_RIGHT, key, modifiers);
            int vertical = direction(KeyMappings.MOVE_UP, KeyMappings.MOVE_DOWN, key, modifiers);
            if (horizontal == 0 && vertical == 0) {
                return false;
            }
            List<String> moving = movable();
            history.change(space().move(layout(), moving, horizontal * step, vertical * step), "key", Util.getMillis(),
                    description("move", moving).getString());
        } else {
            return false;
        }
        return true;
    }

    private void restore(boolean redo) {
        HudLayout previousLayout = history.current();
        List<String> previous = movable();
        (redo ? history.redo() : history.undo()).ifPresent(description ->
                notify(HudPanel.text(redo ? "history.redo" : "history.undo", description)));
        normalizeSelection();
        List<String> roots = movable();
        boolean different = roots.stream().map(id -> layout().rule(id).scale()).distinct().count() > 1;
        if (!previous.equals(roots) || different != relative()) {
            selectionChanged();
        } else {
            normalizeRelativeBase();
        }
        panel.historyRestored(previousLayout);
    }

    private static int direction(KeyMapping negative, KeyMapping positive, InputConstants.Key key, int modifiers) {
        if (KeyMappings.matches(negative, key, modifiers)) {
            return -1;
        }
        return KeyMappings.matches(positive, key, modifiers) ? 1 : 0;
    }

    private boolean releasePreview(InputConstants.Key key) {
        if (previewKey == null) {
            return false;
        }
        if (previewKey.equals(key)) {
            previewKey = null;
        }
        return true;
    }

    boolean keyReleased(KeyEvent event) {
        InputConstants.Key key = InputConstants.getKey(event);
        modifiers.release(key);
        canvas.updateSnap();
        if (key.equals(hideKey)) {
            hideKey = null;
            return true;
        }
        return releasePreview(key) || panel.keyReleased(event) || panel.editing() || panel.modal();
    }

    boolean charTyped(CharacterEvent event) {
        return previewKey != null || panel.charTyped(event);
    }
}
