package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.client.hud.HudBox;
import net.zhaiji.shatter.client.hud.HudGroups;
import net.zhaiji.shatter.client.hud.HudHistory;
import net.zhaiji.shatter.client.hud.HudLayers;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudProfiles;
import net.zhaiji.shatter.client.hud.HudRule;
import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;
import net.zhaiji.shatter.client.hud.HudSpace;
import net.zhaiji.shatter.client.hud.HudTransform;
import net.zhaiji.shatter.client.key.HudModifiers;
import net.zhaiji.shatter.client.key.KeyMappings;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import net.zhaiji.shatter.client.scale.ScaleRules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class HudEditor {
    final HudModifiers modifiers = new HudModifiers();
    private final HudLayout initial;
    private final String profileId = HudProfiles.current().id();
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
    private HudLayout controlPreview;
    private long messageUntil;
    private Component message;

    HudEditor(HudLayout initial, Runnable returnToScale) {
        this.initial = initial;
        this.history = new HudHistory(this.initial);
        this.returnToScale = returnToScale;
        this.canvas = new HudCanvas(this);
        this.panel = new HudPanel(this);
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
        HudCanvas.addHandles(boxes, space.resizeBounds(layout(), movable()), projection.scale());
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
        history.change(space().protectLocked(history.current(), next), "", Util.getMillis());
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
        if (adjustable()) {
            change(resized(space(), percent));
        }
    }

    private HudLayout resized(HudSpace space, int percent) {
        HudLayout initial = history.current();
        List<String> roots = movable();
        if (roots.isEmpty()) {
            return initial;
        }
        if (relative()) {
            double target = relativeBase * Math.clamp(percent, 25, 400) / 100;
            return space.resize(initial, roots, target / space.scale(initial, roots.getFirst()));
        }
        return space.resizeToPercent(initial, roots, percent);
    }

    void beginSlider() {
        sliderSpace = space().snapshot();
        controlPreview = history.current();
    }

    void previewPercent(int percent) {
        if (sliderSpace == null) {
            setPercent(percent);
        } else {
            // 每帧从按下时的布局计算，避免往返拖动积累误差。
            controlPreview = resized(sliderSpace, percent);
        }
    }

    void endControl(boolean commit) {
        if (commit && controlPreview != null) {
            change(controlPreview);
        }
        controlPreview = null;
        sliderSpace = null;
    }

    void scrollSize(double amount) {
        if (amount != 0 && adjustable()) {
            int target = percent() + (amount > 0 ? 1 : -1) * modifiers.scaleStep(0);
            history.change(resized(space(), target), "wheel", Util.getMillis());
        }
    }

    void position(Anchor anchor) {
        if (selection.size() == 1 && adjustable()) {
            change(space().position(layout(), primary(), anchor));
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
                rule = new HudRule(Anchor.NATIVE, original.offsetX(), original.offsetY(), rule.scale(), rule.locked(), rule.link(), rule.parent());
            }
            if (size) {
                rule = rule.scale(current.clampScale(id, original.scale()));
            }
            changes.put(id, rule);
        }
        HudLayout next = space.apply(current, changes);
        if (position && size) {
            return next.toggleHidden(changes.keySet().stream().filter(current::explicitlyHidden).toList());
        }
        return next;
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
        change(reset(true, false));
    }

    void resetScale() {
        change(reset(false, true));
        selectionChanged();
    }

    void resetSelected() {
        change(reset(true, true));
        selectionChanged();
    }

    void resetLayout(boolean includeLocked) {
        change(includeLocked ? layout().resetAll() : layout().resetUnlocked());
        clear();
    }

    void recover() {
        HudSpace space = space();
        List<String> moving = movable();
        HudBox range = space.resizeBounds(layout(), moving);
        if (range != null) {
            change(space.move(layout(), moving, space.width() * 0.5 - range.centerX(), space.height() * 0.5 - range.centerY()));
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
        change(next);
        groupId = "";
        setSelection(members);
    }

    List<String> linkSources() {
        if (editingGroup()) {
            return List.of();
        }
        return selection.stream().filter(this::editable).filter(id -> !locked(id) && layout().rule(id).link() != Link.GROUP).toList();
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
                change(linked);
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
        return layout().followers(primary()).stream().filter(this::available).toList();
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
        change(next);
        selectionChanged();
    }

    boolean selectFollower(String id) {
        if (!followers().contains(id)) {
            return false;
        }
        groupId = "";
        select(id, false);
        return true;
    }

    boolean canRestoreBinding() {
        if (selection.size() != 1 || editingGroup() || locked(primary())) {
            return false;
        }
        HudRule initial = HudRule.initial(primary());
        return (initial.link() == Link.FOLLOW || initial.link() == Link.FULL) && !layout().rule(primary()).equals(initial)
                && available(initial.parent()) && !locked(initial.parent()) && !layout().follows(initial.parent(), primary());
    }

    void restoreBinding() {
        if (canRestoreBinding()) {
            try {
                HudLayout restored = layout().restoreBinding(primary());
                if (restored == layout()) {
                    showMessage("binding_scale_limit");
                    return;
                }
                change(restored);
                selectionChanged();
            } catch (IllegalArgumentException cycle) {
                showMessage("cycle");
            }
        }
    }

    void detachSelf() {
        detach(linkSources());
    }

    List<String> detachableFollowers() {
        return locked(primary()) ? List.of() : followers().stream().filter(id -> !locked(id)).toList();
    }

    void detachFollowers() {
        detach(detachableFollowers());
    }

    private void detach(List<String> sources) {
        HudSpace space = space();
        HudLayout next = layout();
        for (String id : sources) {
            if (!following(id)) {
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
        change(next);
        selectionChanged();
    }

    void showMessage(String key) {
        notify(HudPanel.text(key));
    }

    void notify(Component notification) {
        message = notification;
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

    boolean currentProfile() {
        return profileId.equals(HudProfiles.current().id());
    }

    void save() {
        if (changed() && (!currentProfile() || !ScaleRules.saveLayout(history.current()))) {
            showMessage("save_failed");
            return;
        }
        returnToScale.run();
    }

    void discard() {
        returnToScale.run();
    }

    boolean changed() {
        return !initial.equals(history.current());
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

    void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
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
        if (!panel.modal()) {
            canvas.render(graphics, mouseX, mouseY, panel);
        }
        if (panelVisible()) {
            panel.render(graphics, mouseX, mouseY, partialTick);
        }
        if (message != null && Util.getMillis() < messageUntil) {
            graphics.drawCenteredString(Minecraft.getInstance().font, message, graphics.guiWidth() / 2, graphics.guiHeight() / 2, 0xFFFF80);
        }
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(button);
        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            modifiers.press(key);
            canvas.updateSnap();
        }
        if (previewKey != null || canvas.busy() || panel.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            canvas.start(mouseX, mouseY, modifiers.multiSelect());
        } else if (!panel.editing()) {
            shortcut(key, 0);
        }
        return true;
    }

    boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (previewKey == null && button == 0 && canvas.busy()) {
            canvas.drag(mouseX, mouseY);
            return true;
        }
        return previewKey != null || panel.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    boolean mouseReleased(double mouseX, double mouseY, int button) {
        InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(button);
        modifiers.release(key);
        canvas.updateSnap();
        if (key.equals(hideKey)) {
            hideKey = null;
            return true;
        }
        if (releasePreview(key)) {
            return true;
        }
        if (button == 0 && canvas.busy()) {
            canvas.finish(mouseX, mouseY);
            normalizeRelativeBase();
            return true;
        }
        return panel.mouseReleased(mouseX, mouseY, button);
    }

    boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (previewKey != null || canvas.busy() || scrollY == 0 || panel.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        scrollSize(scrollY);
        return true;
    }

    boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        this.modifiers.press(key);
        canvas.updateSnap();
        if (canvas.busy() || previewKey != null) {
            if (keyCode == InputConstants.KEY_ESCAPE) {
                cancelInteraction();
            }
            return true;
        }
        if (panel.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == InputConstants.KEY_ESCAPE) {
            back();
            return true;
        }
        if (KeyMappings.matches(KeyMappings.OPEN_SCALE_SCREEN, key, modifiers)) {
            return false;
        }
        return shortcut(key, modifiers) || panel.modal();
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
            history.change(space().move(layout(), movable(), horizontal * step, vertical * step), "key", Util.getMillis());
        } else {
            return false;
        }
        return true;
    }

    private void restore(boolean redo) {
        HudLayout previousLayout = history.current();
        List<String> previous = movable();
        if (redo) {
            history.redo();
        } else {
            history.undo();
        }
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

    boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        this.modifiers.release(key);
        canvas.updateSnap();
        if (key.equals(hideKey)) {
            hideKey = null;
            return true;
        }
        return releasePreview(key) || panel.keyReleased(keyCode, scanCode, modifiers) || panel.editing() || panel.modal();
    }

    boolean charTyped(char character, int modifiers) {
        return previewKey != null || panel.charTyped(character, modifiers);
    }
}
