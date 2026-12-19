package net.zhaiji.shatter.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.gui.GuiLayerManager;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HudLayers {
    private record Frame(GuiGraphics graphics, HudLayout layout, boolean editing, Map<String, HudBox> measured) {}

    private static final Map<ResourceLocation, String> NAMES = new LinkedHashMap<>();
    private static final Map<String, HudBox> BOUNDS = new HashMap<>();
    private static final Map<String, HudBox> VIEW = Collections.unmodifiableMap(BOUNDS);
    private static final Set<String> VISIBLE = new HashSet<>();
    private static final Set<String> FULL_SCREEN = new HashSet<>();
    private static final Set<String> SAMPLED = new HashSet<>();
    private static final Set<String> INTERNAL = Set.of("appleskin:health_offset", "appleskin:food_offset");
    private static final Set<String> MASKS = Set.of("minecraft:camera_overlays", "minecraft:sleep_overlay");
    private static List<GuiLayerManager.NamedLayer> registered = List.of();
    private static List<String> ids = List.of();
    private static WeakReference<ClientLevel> level = new WeakReference<>(null);
    private static int width;
    private static int height;
    private static Frame frame;

    private HudLayers() {}

    public static void register(List<GuiLayerManager.NamedLayer> layers) {
        registered = List.copyOf(layers);
        NAMES.clear();
        for (var layer : layers) {
            NAMES.put(layer.name(), layer.name().toString());
        }
        ids = List.copyOf(NAMES.values());
        width = 0;
    }

    public static List<String> ids() {
        return ids;
    }

    public static boolean internal(String id) {
        return INTERNAL.contains(id);
    }

    public static boolean editable(String id) {
        return ids.contains(id) && !internal(id) && !MASKS.contains(id) && !FULL_SCREEN.contains(id);
    }

    public static boolean visible(String id) {
        return VISIBLE.contains(id);
    }

    public static Map<String, HudBox> bounds() {
        return VIEW;
    }

    public static void frame(GuiGraphics graphics, List<GuiLayerManager.NamedLayer> layers, Runnable render) {
        HudLayout layout = HudRuntime.current();
        boolean editing = HudRuntime.editing();
        VISIBLE.clear();
        if (!editing && layout.empty()) {
            render.run();
            return;
        }
        if (!registered.equals(layers)) {
            register(layers);
        }
        ClientLevel currentLevel = Minecraft.getInstance().level;
        if (width != graphics.guiWidth() || height != graphics.guiHeight() || level.get() != currentLevel) {
            width = graphics.guiWidth();
            height = graphics.guiHeight();
            level = new WeakReference<>(currentLevel);
            FULL_SCREEN.clear();
            SAMPLED.clear();
            BOUNDS.clear();
            HudChat.position(0, 0);
            VanillaHudBounds.seed(BOUNDS, width, height);
            BOUNDS.keySet().retainAll(ids);
        }
        Frame previous = frame;
        frame = new Frame(graphics, layout, editing, new HashMap<>());
        try {
            render.run();
            // 同帧内父层和覆盖层必须用同一份原始坐标计算变换。
            BOUNDS.putAll(frame.measured());
        } finally {
            frame = previous;
        }
    }

    public static boolean active(GuiGraphics graphics) {
        return frame != null && frame.graphics() == graphics;
    }

    public static void render(ResourceLocation name, Runnable render) {
        String id = NAMES.get(name);
        if (id == null || internal(id) || MASKS.contains(id) || FULL_SCREEN.contains(id)) {
            render.run();
            return;
        }
        if (frame.layout().hidden(id)) {
            HudMeasurement.hide(frame.graphics(), () -> draw(id, render, true));
        } else {
            draw(id, render, false);
        }
    }

    private static void draw(String id, Runnable render, boolean hidden) {
        HudTransform transform = frame.layout().transform(id, BOUNDS, width, height);
        if (!frame.editing() && transform.identity() && !frame.layout().requiresBounds(id) && !hidden) {
            render.run();
            return;
        }
        // 未知图层先原样绘制一次，以识别全屏遮罩；共享父层变换的覆盖层已有基准。
        if (!BOUNDS.containsKey(id) && SAMPLED.add(id) && frame.layout().rule(id).link() != HudRule.Link.OVERLAY) {
            transform = HudTransform.IDENTITY;
        }
        HudBox measured = HudMeasurement.draw(frame.graphics(), transform, render);
        if (measured == null) {
            return;
        }
        if (measured.left() <= 1 && measured.top() <= 1 && measured.right() >= width - 1 && measured.bottom() >= height - 1) {
            FULL_SCREEN.add(id);
            BOUNDS.remove(id);
            return;
        }
        if (!hidden) {
            VISIBLE.add(id);
        }
        frame.measured().put(id, VanillaHudBounds.stabilize(id, measured, width, height));
    }
}
