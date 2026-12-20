package net.zhaiji.shatter.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import net.zhaiji.shatter.api.client.RegisterHudEvent.Context;
import net.zhaiji.shatter.client.screen.ScaleAdjustmentScreen;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HudLayers {
    public enum Origin { LIVE, PREVIEW, PROVIDED, HISTORY, UNKNOWN }

    private record Layer(String id, HudLayerBounds bounds, boolean hidden, boolean provider) {}
    private record Plan(HudLayout layout, boolean editing, Map<ResourceLocation, Layer> layers, List<Layer> tracked,
                        boolean providers, Map<String, HudTransform> transforms) {}
    private record Frame(GuiGraphics graphics, Plan plan) {}

    private static final Map<ResourceLocation, String> NAMES = new LinkedHashMap<>();
    private static final Map<String, HudLayerBounds> STATES = new HashMap<>();
    private static final Map<String, HudBox> BOUNDS = new HashMap<>();
    private static final Map<String, HudBox> VIEW = Collections.unmodifiableMap(BOUNDS);
    private static final Set<String> VISIBLE = new HashSet<>();
    private static final Set<String> FULL_SCREEN = new HashSet<>();
    private static final Set<String> MASKS = Set.of("minecraft:camera_overlays", "minecraft:sleep_overlay");
    private static List<GuiLayerManager.NamedLayer> registered = List.of();
    private static List<String> ids = List.of();
    private static List<String> previews = List.of();
    private static WeakReference<ClientLevel> level = new WeakReference<>(null);
    private static int width;
    private static int height;
    private static HudExtensions extensions;
    private static Plan plan;
    private static Frame frame;

    private HudLayers() {}

    public static void register(List<GuiLayerManager.NamedLayer> layers) {
        registered = List.copyOf(layers);
        NAMES.clear();
        for (var layer : layers) {
            NAMES.put(layer.name(), layer.name().toString());
        }
        ids = List.copyOf(NAMES.values());
        reset();
        if (extensions == null) {
            extensions = new HudExtensions();
        }
        extensions.install(NAMES);
    }

    private static void reset() {
        width = 0;
        plan = null;
        previews = List.of();
        FULL_SCREEN.clear();
        VISIBLE.clear();
        STATES.clear();
        BOUNDS.clear();
        HudChat.position(0, 0);
    }

    public static List<String> ids() {
        return ids;
    }

    public static boolean internal(String id) {
        return extensions != null && extensions.internal(id);
    }

    public static boolean known(String id) {
        return extensions != null && extensions.known(id);
    }

    public static boolean editable(String id) {
        return ids.contains(id) && !internal(id) && !MASKS.contains(id) && !FULL_SCREEN.contains(id);
    }

    public static boolean visible(String id) {
        return VISIBLE.contains(id);
    }

    public static Origin origin(String id) {
        HudLayerBounds state = STATES.get(id);
        return state == null ? Origin.UNKNOWN : state.origin();
    }

    public static Map<String, HudBox> bounds() {
        return VIEW;
    }

    private static Plan plan(HudLayout layout, boolean editing) {
        if (plan == null || plan.layout() != layout || plan.editing() != editing) {
            Map<ResourceLocation, Layer> layers = new LinkedHashMap<>();
            List<Layer> tracked = new ArrayList<>();
            NAMES.forEach((name, id) -> {
                boolean measure = editing || layout.requiresBounds(id);
                boolean hidden = layout.hidden(id);
                if (editable(id) && (measure || hidden || !layout.rule(id).equals(HudRule.DEFAULT))) {
                    Layer layer = new Layer(id, measure ? STATES.get(id) : null, hidden, extensions.hasBounds(id));
                    layers.put(name, layer);
                    if (measure) {
                        tracked.add(layer);
                    }
                }
            });
            plan = new Plan(layout, editing, Map.copyOf(layers), List.copyOf(tracked), tracked.stream().anyMatch(Layer::provider), new HashMap<>());
        }
        return plan;
    }

    public static void frame(GuiGraphics graphics, List<GuiLayerManager.NamedLayer> layers, Runnable render) {
        HudLayout layout = HudRuntime.current();
        boolean editing = HudRuntime.editing();
        VISIBLE.clear();
        if (!editing && !layout.active()) {
            clearPreviews(List.of());
            render.run();
            return;
        }
        if (!registered.equals(layers)) {
            register(layers);
            layout = HudRuntime.current();
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (width != graphics.guiWidth() || height != graphics.guiHeight() || level.get() != minecraft.level) {
            reset();
            width = graphics.guiWidth();
            height = graphics.guiHeight();
            level = new WeakReference<>(minecraft.level);
            VanillaHudBounds.seed(BOUNDS, width, height);
            BOUNDS.keySet().retainAll(ids);
            for (String id : ids) {
                STATES.put(id, new HudLayerBounds(BOUNDS.get(id)));
            }
        }
        clearPreviews(editing && minecraft.screen instanceof ScaleAdjustmentScreen editor ? editor.hudPreviews() : List.of());
        Plan current = plan(layout, editing);
        Frame previous = frame;
        frame = new Frame(graphics, current);
        try {
            prepare(minecraft, current);
            render.run();
            finish(current, graphics);
        } finally {
            frame = previous;
        }
    }

    private static void clearPreviews(List<String> selected) {
        for (String id : previews) {
            HudLayerBounds state = STATES.get(id);
            if (state != null && !selected.contains(id)) {
                state.preview(null);
                publish(id, state.source());
            }
        }
        previews = selected;
    }

    private static void prepare(Minecraft minecraft, Plan current) {
        // 无边界依赖的变换在布局或窗口变化前保持不变。
        if (current.tracked().isEmpty()) {
            return;
        }
        // 保留缓存节点，只让上帧的变换失效，避免每帧为每个图层重新分配节点。
        current.transforms().replaceAll((id, transform) -> null);
        Context context = current.providers() && minecraft.player != null ? new Context(width, height, minecraft.player) : null;
        // 图层顺序不一定是父层在先，渲染前统一准备本帧的变换基准。
        for (Layer layer : current.tracked()) {
            String id = layer.id();
            HudBox trusted = null;
            HudBox fallback = null;
            if (layer.provider() && context != null) {
                trusted = extensions.bounds(id, context, false);
                if (trusted == null) {
                    fallback = extensions.bounds(id, context, true);
                }
            }
            publish(id, layer.bounds().prepare(trusted, fallback));
        }
    }

    private static void finish(Plan current, GuiGraphics graphics) {
        for (Layer layer : current.tracked()) {
            if (!FULL_SCREEN.contains(layer.id())) {
                publish(layer.id(), layer.bounds().source());
            }
        }
        for (String id : previews) {
            if (!editable(id) || visible(id)) {
                continue;
            }
            HudLayerBounds state = STATES.get(id);
            HudBox sample = null;
            if (!current.layout().hidden(id)) {
                // 仅用上次示例范围反算预览变换，不用它作为真实图层的缩放支点或历史。
                publish(id, state.previewSource());
                HudTransform transform = current.layout().transform(id, BOUNDS, width, height);
                sample = extensions.preview(id, graphics, transform, state.source());
            }
            state.preview(sample);
            publish(id, state.previewSource());
        }
    }

    private static void publish(String id, HudBox box) {
        if (box == null) {
            BOUNDS.remove(id);
        } else {
            BOUNDS.put(id, box);
        }
    }

    public static boolean active(GuiGraphics graphics) {
        return frame != null && frame.graphics() == graphics;
    }

    public static void render(ResourceLocation name, Runnable render) {
        Layer layer = frame.plan().layers().get(name);
        if (layer == null) {
            render.run();
        } else if (layer.hidden()) {
            HudMeasurement.hide(frame.graphics(), () -> draw(layer, render));
        } else {
            draw(layer, render);
        }
    }

    private static void draw(Layer layer, Runnable render) {
        String id = layer.id();
        Plan current = frame.plan();
        HudTransform transform = current.layout().transform(id, BOUNDS, width, height, current.transforms());
        HudLayerBounds state = layer.bounds();
        if (state == null || !current.editing() && state.trusted()) {
            HudMeasurement.transform(frame.graphics(), transform, render);
            return;
        }
        HudBox measured = HudMeasurement.draw(frame.graphics(), transform, render);
        if (measured == null) {
            return;
        }
        if (!state.trusted() && measured.left() <= 1 && measured.top() <= 1 && measured.right() >= width - 1 && measured.bottom() >= height - 1) {
            if (!layer.provider()) {
                FULL_SCREEN.add(id);
                BOUNDS.remove(id);
                STATES.remove(id);
                // 刷新注册快照，通知编辑器清除失效选区和列表项。
                ids = List.copyOf(NAMES.values());
                plan = null;
            }
            return;
        }
        if (!layer.hidden()) {
            VISIBLE.add(id);
        }
        state.measured(VanillaHudBounds.stabilize(id, measured, width, height));
    }
}
