package net.zhaiji.shatter.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.zhaiji.shatter.Shatter;
import net.zhaiji.shatter.client.hud.HudBox;
import net.zhaiji.shatter.client.hud.HudBox.Corner;
import net.zhaiji.shatter.client.hud.HudLayers;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudRule;
import net.zhaiji.shatter.client.hud.HudRule.Anchor;
import net.zhaiji.shatter.client.hud.HudRule.Link;
import net.zhaiji.shatter.client.hud.HudSnap;
import net.zhaiji.shatter.client.hud.HudSpace;
import net.zhaiji.shatter.client.hud.HudTransform;
import net.zhaiji.shatter.client.key.KeyMappings;
import net.zhaiji.shatter.client.scale.ScaleRuntime;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class HudCanvas {
    private enum HitMode { SELECT, LOCK }
    private static final int SELECTED = 0xFFFFFFFF;
    private static final int LINKED = 0xCCAAAAAA;
    private static final int GUIDE = 0xFFFFFFA0;
    private static final int SHADOW = 0xCF000000;
    private static final Identifier LOCK = Identifier.fromNamespaceAndPath(Shatter.MOD_ID, "lock");
    private static final int LOCK_WIDTH = 9;
    private static final int LOCK_HEIGHT = 10;
    private final HudEditor editor;
    private final HudSnap snap = new HudSnap();
    private HudLayout pending;
    private Gesture gesture;
    private boolean dragStarted;
    private HudBox marquee;
    private double pointerX;
    private double pointerY;
    private String lastClick = "";
    private long clickTime;
    private double clickX;
    private double clickY;

    private record Gesture(double startX, double startY, double ratio, HudLayout initial, HudSpace space,
                           List<String> moving, List<HudBox> targets, HudBox range, String target, boolean additive, Corner corner) {}

    private record Handle(Corner corner, int column, int row) {
        double distance(double mouseX, double mouseY) {
            return Math.hypot(mouseX - column - 0.5, mouseY - row - 0.5);
        }

        void draw(GuiGraphicsExtractor graphics, boolean highlighted) {
            int radius = highlighted ? 3 : 2;
            graphics.fill(column - radius, row - radius, column + radius + 1, row + radius + 1, 0xFF000000);
            graphics.fill(column - radius + 1, row - radius + 1, column + radius, row + radius, highlighted ? GUIDE : SELECTED);
        }
    }

    HudCanvas(HudEditor editor) {
        this.editor = editor;
    }

    HudLayout pending() {
        return pending;
    }

    boolean busy() {
        return gesture != null;
    }

    void cancel() {
        pending = null;
        gesture = null;
        dragStarted = false;
        marquee = null;
        snap.clear();
    }

    static double ratio() {
        Minecraft minecraft = Minecraft.getInstance();
        return ScaleRuntime.hud(minecraft).scale() / ScaleRuntime.screen(minecraft, minecraft.screen).scale();
    }

    static HudBox placeholder(HudSpace space, HudLayout layout, String id) {
        HudRule rule = layout.rule(id);
        if (HudLayout.isGroup(id) || rule.link() != Link.NONE || space.bounds().containsKey(id)) {
            return null;
        }
        double width = Math.min(84, space.width());
        double height = Math.min(18, space.height());
        double left = (space.width() - width) * rule.anchor().horizontal() + rule.offsetX();
        double top = (space.height() - height) * rule.anchor().vertical() + rule.offsetY();
        return new HudBox(left, top, left + width, top + height);
    }

    private String hit(HudSpace space, double mouseX, double mouseY, double ratio, HitMode mode) {
        HudLayout layout = editor.layout();
        double horizontal = mouseX / ratio;
        double vertical = mouseY / ratio;
        String nearby = "";
        String overlay = "";
        String nearbyOverlay = "";
        if (editor.selection().size() == 1) {
            String selected = editor.primary();
            if (editor.editable(selected) && (mode == HitMode.LOCK || !editor.locked(selected))) {
                HudBox box = space.box(layout, selected);
                if (box == null && layout.rule(selected).link() == Link.NONE) {
                    box = placeholder(space, layout, selected);
                }
                if (box != null && box.contains(horizontal, vertical, 0) && !editor.visible(selected)) {
                    return selected;
                }
            }
        }
        for (String id : HudLayers.ids().reversed()) {
            if (!editor.editable(id) || !editor.visible(id)) {
                continue;
            }
            String target = editor.target(id);
            if (!editor.editable(target) || mode != HitMode.LOCK && editor.locked(target)) {
                continue;
            }
            HudBox box = space.box(layout, id);
            if (box == null) {
                continue;
            }
            boolean exact = box.contains(horizontal, vertical, 0);
            if (!exact && !box.contains(horizontal, vertical, 3 / ratio)) {
                continue;
            }
            boolean defer = layout.rule(id).link() == Link.FULL && !editor.selected(id);
            if (exact) {
                if (!defer) {
                    return target;
                }
                if (overlay.isEmpty()) {
                    overlay = target;
                }
            } else if (!defer && nearby.isEmpty()) {
                nearby = target;
            } else if (defer && nearbyOverlay.isEmpty()) {
                nearbyOverlay = target;
            }
        }
        if (!overlay.isEmpty()) {
            return overlay;
        }
        return nearby.isEmpty() ? nearbyOverlay : nearby;
    }

    private static List<Handle> handles(HudBox range, double ratio) {
        if (range == null) {
            return List.of();
        }
        Screen screen = Minecraft.getInstance().screen;
        int left = (int) Math.floor(range.left() * ratio) - 1;
        int top = (int) Math.floor(range.top() * ratio) - 1;
        int right = (int) Math.ceil(range.right() * ratio);
        int bottom = (int) Math.ceil(range.bottom() * ratio);
        if (left > screen.width || right < 0 || top > screen.height || bottom < 0) {
            return List.of();
        }
        // 细条的手柄向外让开，贴边时向内收，给中间的拖动区留出空间。
        int centerX = Math.clamp((left + right) / 2, 7, screen.width - 8);
        int centerY = Math.clamp((top + bottom) / 2, 7, screen.height - 8);
        left = Math.clamp(left, 2, centerX - 5);
        right = Math.clamp(right, centerX + 5, screen.width - 3);
        top = Math.clamp(top, 2, centerY - 5);
        bottom = Math.clamp(bottom, centerY + 5, screen.height - 3);
        return List.of(new Handle(Corner.TOP_LEFT, left, top), new Handle(Corner.TOP_RIGHT, right, top),
                new Handle(Corner.BOTTOM_LEFT, left, bottom), new Handle(Corner.BOTTOM_RIGHT, right, bottom));
    }

    static void addHandles(List<HudBox> boxes, HudBox range, double ratio) {
        for (Handle handle : handles(range, ratio)) {
            boxes.add(new HudBox(handle.column(), handle.row(), handle.column() + 1, handle.row() + 1));
        }
    }

    private static Corner hitHandle(List<Handle> handles, double mouseX, double mouseY) {
        for (Handle handle : handles) {
            if (handle.distance(mouseX, mouseY) <= 4.5) {
                return handle.corner();
            }
        }
        return null;
    }

    void start(double mouseX, double mouseY, boolean additive) {
        HudSpace space = editor.space().snapshot();
        double ratio = ratio();
        HudLayout initial = editor.layout();
        if (!editor.editingGroup() && editor.modifiers.lock()) {
            String target = hit(space, mouseX, mouseY, ratio, HitMode.LOCK);
            if (!target.isEmpty()) {
                editor.toggleLock(target);
            }
            return;
        }
        List<String> selected = editor.movable();
        HudBox selection = space.resizeBounds(initial, selected);
        Corner corner = hitHandle(handles(selection, ratio), mouseX, mouseY);
        if (corner != null) {
            gesture = new Gesture(mouseX, mouseY, ratio, initial, space, selected, List.of(), selection, "", false, corner);
            return;
        }
        String target = hit(space, mouseX, mouseY, ratio, HitMode.SELECT);
        boolean doubleClick = !additive && HudLayout.isGroup(target) && target.equals(lastClick)
                && Util.getMillis() - clickTime <= 250 && Math.hypot(mouseX - clickX, mouseY - clickY) < 4;
        lastClick = "";
        if (doubleClick && editor.primary().equals(target) && editor.selection().size() == 1) {
            editor.enterGroup();
            String member = hit(space, mouseX, mouseY, ratio, HitMode.SELECT);
            if (!member.isEmpty()) {
                editor.select(member, false);
            }
            return;
        }
        if (target.isEmpty()) {
            gesture = new Gesture(mouseX, mouseY, ratio, initial, space, List.of(), List.of(), null, target, additive, null);
            return;
        }
        if (additive || !editor.controls(target)) {
            editor.select(target, additive);
        }
        if (!editor.controls(target)) {
            return;
        }
        if (initial.rule(target).link() == Link.FULL && !editor.adjustableSelection().contains(initial.root(target))) {
            // 允许松开时单选叠层，但不能借它拖走选区中无关的元素。
            if (!additive && editor.selection().size() > 1) {
                gesture = new Gesture(mouseX, mouseY, ratio, initial, space, List.of(), List.of(), null, target, false, null);
            }
            return;
        }
        List<String> moving = editor.movable();
        if (moving.size() == 1 && moving.getFirst().equals(target)) {
            HudBox placeholder = placeholder(space, initial, target);
            if (placeholder != null) {
                gesture = new Gesture(mouseX, mouseY, ratio, initial, space, moving, List.of(), placeholder, target, additive, null);
                return;
            }
        }
        HudBox range = null;
        List<HudBox> targets = new ArrayList<>();
        targets.add(new HudBox(0, 0, space.width(), space.height()));
        for (String id : editor.ids()) {
            if (!editor.editable(id) || !editor.visible(id) && !editor.selected(id)) {
                continue;
            }
            HudBox box = space.box(initial, id);
            if (box == null) {
                continue;
            }
            if (moving.contains(editor.target(id))) {
                range = range == null ? box : range.union(box);
            } else if (editor.visible(id) && moving.stream().noneMatch(parent -> initial.follows(id, parent))) {
                targets.add(box);
            }
        }
        gesture = new Gesture(mouseX, mouseY, ratio, initial, space, moving, targets, range, target, additive, null);
    }

    void drag(double mouseX, double mouseY) {
        double horizontal = mouseX - gesture.startX();
        double vertical = mouseY - gesture.startY();
        if (!dragStarted && Math.hypot(horizontal, vertical) < 2) {
            return;
        }
        dragStarted = true;
        pointerX = mouseX;
        pointerY = mouseY;
        if (gesture.range() == null) {
            if (gesture.target().isEmpty()) {
                marquee = new HudBox(Math.min(mouseX, gesture.startX()), Math.min(mouseY, gesture.startY()),
                        Math.max(mouseX, gesture.startX()), Math.max(mouseY, gesture.startY()));
            }
            return;
        }
        if (gesture.corner() != null) {
            pending = gesture.space().resizeFromCorner(gesture.initial(), gesture.moving(), gesture.range(),
                    gesture.corner(), horizontal / gesture.ratio(), vertical / gesture.ratio());
            return;
        }
        HudBox moving = gesture.range().move(horizontal / gesture.ratio(), vertical / gesture.ratio());
        if (gesture.targets().isEmpty()) {
            // 只保存目标中心，不把占位框的虚拟尺寸写入偏移或吸附计算。
            HudSpace space = gesture.space();
            HudLayout centered = space.position(gesture.initial(), gesture.moving().getFirst(), Anchor.CENTER);
            pending = space.move(centered, gesture.moving(), moving.centerX() - space.width() * 0.5, moving.centerY() - space.height() * 0.5);
            return;
        }
        if (gesture.initial().snapping() && !editor.modifiers.bypassSnap()
                && gesture.moving().stream().allMatch(id -> gesture.space().box(gesture.initial(), id) != null)) {
            moving = snap.align(moving, gesture.targets(), 1 / gesture.ratio());
        } else {
            snap.clear();
        }
        pending = gesture.space().move(gesture.initial(), gesture.moving(),
                moving.left() - gesture.range().left(), moving.top() - gesture.range().top());
    }

    private Set<String> marqueeTargets() {
        if (marquee == null) {
            return Set.of();
        }
        Set<String> targets = new LinkedHashSet<>();
        HudTransform projection = new HudTransform(gesture.ratio(), 0, 0);
        for (String id : HudLayers.ids()) {
            String root = editor.target(id);
            if (!editor.editable(id) || !editor.editable(root) || !editor.visible(id) || editor.locked(root)) {
                continue;
            }
            HudBox box = gesture.space().box(gesture.initial(), id);
            if (box != null && box.transform(projection).intersects(marquee)) {
                targets.add(root);
            }
        }
        return marqueeSelection(gesture.initial(), gesture.additive() ? editor.selection() : List.of(), targets);
    }

    static Set<String> marqueeSelection(HudLayout layout, List<String> previous, Set<String> hits) {
        Set<String> selection = new LinkedHashSet<>(previous);
        selection.addAll(hits);
        selection.removeIf(id -> !previous.contains(id) && coveredByParent(layout, id, selection));
        return selection;
    }

    private static boolean coveredByParent(HudLayout layout, String id, Set<String> selection) {
        if (layout.rule(id).link() != Link.FULL) {
            return false;
        }
        // 只沿生效的完全跟随链查找，遇到位置跟随或暂停的关系就停止。
        String root = layout.root(id);
        while (!id.equals(root)) {
            id = layout.rule(id).parent();
            if (selection.contains(id)) {
                return true;
            }
        }
        return false;
    }

    void finish(double mouseX, double mouseY) {
        drag(mouseX, mouseY);
        if (pending != null) {
            editor.change(pending, gesture.corner() != null ? "scale" : "move", gesture.moving());
        } else if (marquee != null) {
            List<String> selection = List.copyOf(marqueeTargets());
            if (!selection.equals(editor.selection())) {
                editor.setSelection(selection);
            }
        } else if (!dragStarted && !gesture.additive() && gesture.corner() == null) {
            String target = gesture.target();
            if (target.isEmpty()) {
                editor.clear();
            } else if (editor.selection().size() > 1) {
                editor.select(target, false);
            }
            if (HudLayout.isGroup(target)) {
                lastClick = target;
                clickTime = Util.getMillis();
                clickX = mouseX;
                clickY = mouseY;
            }
        }
        cancel();
    }

    boolean dragging() {
        return pending != null || marquee != null;
    }

    void updateSnap() {
        if (pending != null && gesture.corner() == null) {
            drag(pointerX, pointerY);
        }
    }

    private static boolean linkedToSelection(HudLayout layout, String id, List<String> selection) {
        for (int index = 0; index < selection.size(); index++) {
            String target = selection.get(index);
            if (layout.follows(id, target) || layout.follows(target, id)) {
                return true;
            }
        }
        return false;
    }

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, HudPanel panel) {
        HudSpace space = editor.space();
        HudLayout layout = editor.layout();
        double ratio = ratio();
        HudTransform projection = new HudTransform(ratio, 0, 0);
        HudBox range = marquee == null ? space.resizeBounds(layout, editor.movable()) : null;
        List<Handle> handles = panel.modal() ? List.of() : handles(range, ratio);
        boolean onCanvas = !panel.blocks(mouseX, mouseY) && !busy();
        boolean locking = onCanvas && !editor.editingGroup() && editor.modifiers.lock();
        Corner corner = busy() ? gesture.corner() : onCanvas && !locking ? hitHandle(handles, mouseX, mouseY) : null;
        String hover = onCanvas && corner == null ? hit(space, mouseX, mouseY, ratio, locking ? HitMode.LOCK : HitMode.SELECT) : "";
        Set<String> candidates = marqueeTargets();
        List<String> selection = editor.selection();
        for (String id : editor.ids()) {
            if (!editor.editable(id)) {
                continue;
            }
            boolean selected = editor.selected(id);
            boolean linked = !selected && linkedToSelection(layout, id, selection);
            boolean visible = editor.visible(id);
            if (!visible && !selected && !linked) {
                continue;
            }
            HudBox box = space.box(layout, id);
            if (box == null) {
                continue;
            }
            HudBox projected = box.transform(projection);
            boolean locked = editor.locked(id);
            if (visible && locked && projected.right() > 0 && projected.bottom() > 0
                    && projected.left() < graphics.guiWidth() && projected.top() < graphics.guiHeight()) {
                int column = Math.clamp((int) Math.ceil(projected.right()) + 2, 0, graphics.guiWidth() - LOCK_WIDTH);
                int row = Math.clamp((int) Math.floor(projected.top()) - LOCK_HEIGHT / 2, 0, graphics.guiHeight() - LOCK_HEIGHT);
                drawLock(graphics, column, row);
            }
            boolean highlighted = marquee == null ? selected || linked || id.equals(hover)
                    : !locked && candidates.contains(id);
            if (highlighted) {
                if (selected && range != null && box.equals(range)) {
                    continue;
                }
                boolean member = selected && range != null;
                frame(graphics, projected, linked || member ? LINKED : SELECTED, member || !selected || !visible);
            }
        }
        if (marquee != null) {
            graphics.fill((int) marquee.left(), (int) marquee.top(), (int) marquee.right(), (int) marquee.bottom(), 0x22FFFFFF);
            frame(graphics, marquee, SELECTED, false);
        } else if (range != null) {
            boolean estimated = selection.size() == 1 && !editor.visible(selection.getFirst());
            frame(graphics, range.transform(projection), SELECTED, estimated);
        }
        if (panel.aligning()) {
            HudBox reference = switch (panel.alignmentReference()) {
                case SCREEN -> new HudBox(0, 0, space.width(), space.height());
                case SELECTION -> {
                    HudBox bounds = range;
                    for (String id : selection) {
                        if (editor.locked(id) && layout.rule(id).link() != Link.FULL) {
                            HudBox box = space.box(layout, id);
                            if (box != null) {
                                bounds = bounds == null ? box : bounds.union(box);
                            }
                        }
                    }
                    yield bounds;
                }
                case FIRST, LOCKED -> space.box(layout, panel.alignmentElement());
            };
            if (reference != null) {
                frame(graphics, reference.transform(projection), GUIDE, false);
            }
        }
        if (Double.isFinite(snap.guideX())) {
            int column = (int) Math.round(snap.guideX() * ratio);
            graphics.fill(column, 0, column + 1, graphics.guiHeight(), GUIDE);
        }
        if (Double.isFinite(snap.guideY())) {
            int row = (int) Math.round(snap.guideY() * ratio);
            graphics.fill(0, row, graphics.guiWidth(), row + 1, GUIDE);
        }
        if (marquee == null && selection.size() == 1) {
            String id = selection.getFirst();
            HudBox placeholder = placeholder(space, layout, id);
            if (placeholder != null) {
                HudBox projected = placeholder.transform(projection);
                frame(graphics, projected, SELECTED, true);
                panel.label(graphics, HudPanel.text("unknown_label", panel.name(id)), projected);
            } else if (!HudLayout.isGroup(id) && corner == null && !busy()) {
                HudLayers.Origin origin = HudLayers.origin(id);
                if (origin == HudLayers.Origin.PREVIEW || origin == HudLayers.Origin.HISTORY) {
                    HudBox box = space.box(layout, id);
                    if (box != null) {
                        String key = origin == HudLayers.Origin.PREVIEW ? "preview_label" : "history_label";
                        panel.label(graphics, HudPanel.text(key, panel.name(id)), box.transform(projection));
                    }
                }
            }
        }
        if (corner != null && range != null) {
            Component hint = busy() ? HudPanel.text("resizing", editor.percent()) : HudPanel.text("drag_corner");
            panel.label(graphics, hint, range.transform(projection));
        } else if (range != null && (Double.isFinite(snap.guideX()) || Double.isFinite(snap.guideY()))
                && !KeyMappings.HUD_BYPASS_SNAP.isUnbound()) {
            panel.label(graphics, HudPanel.text("snap_hint", KeyMappings.HUD_BYPASS_SNAP.getTranslatedKeyMessage()), range.transform(projection));
        } else if (!hover.isEmpty() && !editor.controls(hover)) {
            HudBox box = space.box(layout, hover);
            if (box != null) {
                panel.label(graphics, panel.name(hover), box.transform(projection));
            }
        }
        for (Handle handle : handles) {
            handle.draw(graphics, handle.corner() == corner);
        }
    }

    static void drawLock(GuiGraphicsExtractor graphics, int left, int top) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, LOCK, left, top, LOCK_WIDTH, LOCK_HEIGHT);
    }

    private static void frame(GuiGraphicsExtractor graphics, HudBox box, int color, boolean dashed) {
        int left = Math.max(0, (int) Math.floor(box.left()) - 1);
        int top = Math.max(0, (int) Math.floor(box.top()) - 1);
        int right = Math.min(graphics.guiWidth() - 1, (int) Math.ceil(box.right()));
        int bottom = Math.min(graphics.guiHeight() - 1, (int) Math.ceil(box.bottom()));
        if (right <= left || bottom <= top) {
            return;
        }
        if (dashed) {
            for (int column = left; column <= right; column += 6) {
                int end = Math.min(column + 3, right + 1);
                graphics.fill(column, top, end, top + 1, color);
                graphics.fill(column, bottom, end, bottom + 1, color);
            }
            for (int row = top; row <= bottom; row += 6) {
                int end = Math.min(row + 3, bottom + 1);
                graphics.fill(left, row, left + 1, end, color);
                graphics.fill(right, row, right + 1, end, color);
            }
        } else {
            graphics.outline(left - 1, top - 1, right - left + 3, bottom - top + 3, SHADOW);
            graphics.outline(left, top, right - left + 1, bottom - top + 1, color);
        }
    }
}
