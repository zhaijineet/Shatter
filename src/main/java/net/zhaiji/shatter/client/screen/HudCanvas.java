package net.zhaiji.shatter.client.screen;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.zhaiji.shatter.Shatter;
import net.zhaiji.shatter.client.hud.HudBox;
import net.zhaiji.shatter.client.hud.HudBox.Corner;
import net.zhaiji.shatter.client.hud.HudLayers;
import net.zhaiji.shatter.client.hud.HudLayout;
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
    private static final ResourceLocation LOCK = ResourceLocation.fromNamespaceAndPath(Shatter.MOD_ID, "lock");
    private static final int LOCK_WIDTH = 9;
    private static final int LOCK_HEIGHT = 10;
    private final HudEditor editor;
    private final HudSnap snap = new HudSnap();
    private HudLayout pending;
    private Gesture gesture;
    private HudBox marquee;
    private double pointerX;
    private double pointerY;
    private String lastClick = "";
    private long clickTime;
    private double clickX;
    private double clickY;

    private record Gesture(double startX, double startY, double ratio, HudLayout initial, HudSpace space,
                           List<String> moving, List<HudBox> targets, HudBox range, boolean additive, Corner corner) {}

    private record Handle(Corner corner, int column, int row) {
        double distance(double mouseX, double mouseY) {
            return Math.hypot(mouseX - column - 0.5, mouseY - row - 0.5);
        }

        void draw(GuiGraphics graphics, boolean highlighted) {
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
        marquee = null;
        snap.clear();
    }

    static double ratio() {
        Minecraft minecraft = Minecraft.getInstance();
        return ScaleRuntime.hud(minecraft).scale() / ScaleRuntime.screen(minecraft, minecraft.screen).scale();
    }

    private String hit(HudSpace space, double mouseX, double mouseY, double ratio, HitMode mode) {
        HudLayout layout = editor.layout();
        double horizontal = mouseX / ratio;
        double vertical = mouseY / ratio;
        String nearby = "";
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
            if (box.contains(horizontal, vertical, 0)) {
                return target;
            }
            if (nearby.isEmpty() && box.contains(horizontal, vertical, 3 / ratio)) {
                nearby = target;
            }
        }
        return nearby;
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
            gesture = new Gesture(mouseX, mouseY, ratio, initial, space, selected, List.of(), selection, false, corner);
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
        if (!target.isEmpty()) {
            if (additive || !editor.controls(target)) {
                editor.select(target, additive);
            }
            if (!editor.controls(target)) {
                return;
            }
        }
        List<String> moving = target.isEmpty() ? List.of() : editor.movable();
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
        gesture = new Gesture(mouseX, mouseY, ratio, initial, space, moving, targets, range, additive, null);
    }

    void drag(double mouseX, double mouseY) {
        double horizontal = mouseX - gesture.startX();
        double vertical = mouseY - gesture.startY();
        if (Math.hypot(horizontal, vertical) < 2 && pending == null && marquee == null) {
            return;
        }
        pointerX = mouseX;
        pointerY = mouseY;
        if (gesture.range() == null) {
            marquee = new HudBox(Math.min(mouseX, gesture.startX()), Math.min(mouseY, gesture.startY()),
                    Math.max(mouseX, gesture.startX()), Math.max(mouseY, gesture.startY()));
            return;
        }
        if (gesture.corner() != null) {
            pending = gesture.space().resizeFromCorner(gesture.initial(), gesture.moving(), gesture.range(),
                    gesture.corner(), horizontal / gesture.ratio(), vertical / gesture.ratio());
            return;
        }
        HudBox moving = gesture.range().move(horizontal / gesture.ratio(), vertical / gesture.ratio());
        if (gesture.initial().snapping() && !editor.modifiers.bypassSnap()) {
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
        return targets;
    }

    void finish(double mouseX, double mouseY) {
        drag(mouseX, mouseY);
        if (pending != null) {
            editor.change(pending);
        } else if (!gesture.additive() && gesture.corner() == null && gesture.moving().size() == 1 && HudLayout.isGroup(gesture.moving().getFirst())) {
            lastClick = gesture.moving().getFirst();
            clickTime = Util.getMillis();
            clickX = mouseX;
            clickY = mouseY;
        } else if (gesture.range() == null) {
            if (!gesture.additive()) {
                editor.clear();
            }
            for (String root : marqueeTargets()) {
                if (!editor.selected(root)) {
                    editor.select(root, true);
                }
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

    void render(GuiGraphics graphics, int mouseX, int mouseY, HudPanel panel) {
        HudSpace space = editor.space();
        HudLayout layout = editor.layout();
        double ratio = ratio();
        HudTransform projection = new HudTransform(ratio, 0, 0);
        HudBox range = marquee == null ? space.resizeBounds(layout, editor.movable()) : null;
        List<Handle> handles = handles(range, ratio);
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
            boolean linked = !selected && selection.stream().anyMatch(target -> layout.follows(id, target) || layout.follows(target, id));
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
                if (onCanvas && mouseX >= column && mouseX < column + LOCK_WIDTH && mouseY >= row && mouseY < row + LOCK_HEIGHT) {
                    Component message = KeyMappings.HUD_LOCK.isUnbound() ? HudPanel.text("unlock_fallback")
                            : HudPanel.text("unlock_hint", KeyMappings.HUD_LOCK.getTranslatedKeyMessage());
                    Minecraft.getInstance().screen.setTooltipForNextRenderPass(message);
                }
            }
            boolean highlighted = marquee == null ? selected || linked || id.equals(hover)
                    : !locked && (candidates.contains(id) || gesture.additive() && selected);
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
            frame(graphics, range.transform(projection), SELECTED, false);
        }
        if (Double.isFinite(snap.guideX())) {
            int column = (int) Math.round(snap.guideX() * ratio);
            graphics.fill(column, 0, column + 1, graphics.guiHeight(), GUIDE);
        }
        if (Double.isFinite(snap.guideY())) {
            int row = (int) Math.round(snap.guideY() * ratio);
            graphics.fill(0, row, graphics.guiWidth(), row + 1, GUIDE);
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

    static void drawLock(GuiGraphics graphics, int left, int top) {
        graphics.blitSprite(LOCK, left, top, LOCK_WIDTH, LOCK_HEIGHT);
    }

    private static void frame(GuiGraphics graphics, HudBox box, int color, boolean dashed) {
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
            graphics.renderOutline(left - 1, top - 1, right - left + 3, bottom - top + 3, SHADOW);
            graphics.renderOutline(left, top, right - left + 1, bottom - top + 1, color);
        }
    }
}
