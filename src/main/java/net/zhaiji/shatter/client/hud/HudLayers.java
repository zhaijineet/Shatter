package net.zhaiji.shatter.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.zhaiji.shatter.api.client.RegisterHudEvent.Context;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import net.zhaiji.shatter.client.screen.ScaleAdjustmentScreen;
import org.jetbrains.annotations.Nullable;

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
    public enum Origin { LIVE, PREVIEW, PROVIDED, FALLBACK, PRESET, HISTORY, UNKNOWN }

    private record Layer(String id, HudLayerBounds bounds, boolean hidden, double opacity, boolean provider, Identifier container) {}
    private record Plan(HudLayout layout, boolean inspecting, Map<Identifier, Layer> layers, List<Layer> tracked,
                        boolean providers, Map<String, HudTransform> transforms) {}
    private static final class Frame {
        final GuiGraphicsExtractor graphics;
        final Plan plan;
        final HudTransition transition;
        Identifier container;

        Frame(GuiGraphicsExtractor graphics, Plan plan, HudTransition transition) {
            this.graphics = graphics;
            this.plan = plan;
            this.transition = transition;
        }
    }

    private static final Map<Identifier, String> NAMES = new LinkedHashMap<>();
    private static final Map<String, HudLayerBounds> STATES = new HashMap<>();
    private static final Map<String, HudBox> BOUNDS = new HashMap<>();
    private static final Map<String, HudBox> VIEW = Collections.unmodifiableMap(BOUNDS);
    private static final Set<String> VISIBLE = new HashSet<>();
    private static final Set<String> FULL_SCREEN = new HashSet<>();
    private static final Set<String> MASKS = Set.of("minecraft:camera_overlays", "minecraft:after_camera_decorations", "minecraft:sleep_overlay");
    private static final Set<String> LATE_LAYERS = Set.of(BuiltinHud.SAVING_INDICATOR.toString(), BuiltinHud.DEBUG_OVERLAY.toString());
    private static List<GuiLayerManager.NamedLayer> registered = List.of();
    private static List<String> ids = List.of();
    private static List<String> previews = List.of();
    private static WeakReference<ClientLevel> level = new WeakReference<>(null);
    private static int width;
    private static int height;
    private static double scale;
    private static HudExtensions extensions;
    private static Plan plan;
    private static Frame frame;
    private static Frame deferred;

    private HudLayers() {}

    public static void register(List<GuiLayerManager.NamedLayer> layers) {
        registered = List.copyOf(layers);
        NAMES.clear();
        for (var layer : layers) {
            NAMES.put(layer.name(), layer.name().toString());
        }
        NAMES.putIfAbsent(BuiltinHud.SAVING_INDICATOR, BuiltinHud.SAVING_INDICATOR.toString());
        NAMES.putIfAbsent(BuiltinHud.DEBUG_OVERLAY, BuiltinHud.DEBUG_OVERLAY.toString());
        if (extensions == null) {
            extensions = new HudExtensions();
        }
        extensions.collectElements(NAMES);
        ids = List.copyOf(NAMES.values());
        reset();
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

    @Nullable
    public static String container(String id) {
        Identifier container = extensions == null ? null : extensions.container(id);
        return container == null ? null : container.toString();
    }

    public static boolean displayed(String id) {
        return VISIBLE.contains(id);
    }

    public static boolean visible(String id) {
        return displayed(id);
    }

    public static boolean previewing(String id) {
        HudLayerBounds state = STATES.get(id);
        return state != null && state.previewing();
    }

    public static Origin origin(String id) {
        HudLayerBounds state = STATES.get(id);
        return state == null ? Origin.UNKNOWN : state.origin();
    }

    public static Map<String, HudBox> bounds() {
        return VIEW;
    }

    private static Plan plan(HudLayout layout, boolean inspecting) {
        if (plan == null || plan.layout() != layout || plan.inspecting() != inspecting) {
            Map<Identifier, Layer> layers = new LinkedHashMap<>();
            List<Layer> tracked = new ArrayList<>();
            NAMES.forEach((name, id) -> {
                boolean measure = inspecting || layout.requiresBounds(id);
                boolean hidden = layout.hidden(id);
                if (editable(id) && (measure || hidden || !layout.rule(id).equals(HudRule.DEFAULT))) {
                    Layer layer = new Layer(id, measure ? STATES.get(id) : null, hidden, layout.opacity(id), extensions.hasBounds(id), extensions.container(id));
                    layers.put(name, layer);
                    if (measure) {
                        tracked.add(layer);
                    }
                }
            });
            plan = new Plan(layout, inspecting, Map.copyOf(layers), List.copyOf(tracked), tracked.stream().anyMatch(Layer::provider), new HashMap<>());
        }
        return plan;
    }

    public static void frame(GuiGraphicsExtractor graphics, List<GuiLayerManager.NamedLayer> layers, Runnable render) {
        HudTransition transition = HudTransition.frame();
        if (transition != null && transition.metrics().scale() != ScaleRuntime.scale(Minecraft.getInstance().getWindow())) {
            ScaleRuntime.draw(graphics, transition.metrics(), () -> frame(graphics, layers, render, transition));
            return;
        }
        frame(graphics, layers, render, transition);
    }

    private static void frame(GuiGraphicsExtractor graphics, List<GuiLayerManager.NamedLayer> layers, Runnable render, HudTransition transition) {
        HudLayout layout = transition == null ? HudRuntime.current() : transition.layout();
        boolean editing = HudRuntime.editing();
        // 原版在界面之后才提取这两层，编辑器读取它们上一帧的实际可见性。
        if (editing) {
            VISIBLE.retainAll(LATE_LAYERS);
        } else {
            VISIBLE.clear();
        }
        if (HudCapture.active()) {
            HudCapture.tick(Minecraft.getInstance());
        }
        boolean inspecting = editing || HudCapture.active() || transition != null;
        if (!inspecting && !layout.active()) {
            clearPreviews(List.of());
            render.run();
            return;
        }
        if (!registered.equals(layers)) {
            register(layers);
            layout = HudRuntime.current();
        }
        Minecraft minecraft = Minecraft.getInstance();
        double currentScale = ScaleRuntime.scale(minecraft.getWindow());
        if (width != graphics.guiWidth() || height != graphics.guiHeight() || scale != currentScale || level.get() != minecraft.level) {
            reset();
            HudCapture.invalidateBounds();
            width = graphics.guiWidth();
            height = graphics.guiHeight();
            scale = currentScale;
            level = new WeakReference<>(minecraft.level);
            VanillaHudBounds.seed(BOUNDS, width, height);
            BOUNDS.keySet().retainAll(ids);
            for (String id : ids) {
                STATES.put(id, new HudLayerBounds(BOUNDS.get(id)));
            }
        }
        clearPreviews(editing && minecraft.screen instanceof ScaleAdjustmentScreen editor ? editor.hudPreviews() : List.of());
        Plan current = plan(layout, inspecting);
        Frame previous = frame;
        frame = new Frame(graphics, current, transition);
        try {
            prepare(minecraft, current);
            render.run();
            finish(current, graphics);
            deferred = frame;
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
            // 输入框接管聊天绘制时沿用打开前的支点，不能把一条消息换成整页的预设框。
            if (id.equals("minecraft:chat") && trusted == null && minecraft.gui.getChat().isChatFocused()) {
                continue;
            }
            publish(id, layer.bounds().prepare(trusted, fallback));
        }
    }

    private static void finish(Plan current, GuiGraphicsExtractor graphics) {
        for (Layer layer : current.tracked()) {
            if (!FULL_SCREEN.contains(layer.id())) {
                publish(layer.id(), layer.bounds().source());
            }
        }
        // 先完整发布上帧的示例范围，避免预览跟随关系依赖选择顺序。
        for (String id : previews) {
            if (editable(id) && STATES.get(id).live() == null) {
                HudLayerBounds state = STATES.get(id);
                if (current.layout().hidden(id)) {
                    state.preview(null);
                }
                publish(id, state.previewSource());
            }
        }
        for (String id : previews) {
            if (!LATE_LAYERS.contains(id) && editable(id) && STATES.get(id).live() == null && !current.layout().hidden(id)) {
                HudLayerBounds state = STATES.get(id);
                HudTransform transform = current.layout().transform(id, BOUNDS, width, height);
                HudMeasurement.opacity(graphics, current.layout().opacity(id), () -> state.preview(extensions.preview(id, graphics, transform, state.source())));
            }
        }
        for (String id : previews) {
            if (editable(id) && STATES.get(id).live() == null) {
                publish(id, STATES.get(id).previewSource());
            }
        }
    }

    private static void publish(String id, HudBox box) {
        if (box == null) {
            BOUNDS.remove(id);
        } else {
            BOUNDS.put(id, box);
        }
    }

    public static boolean active(GuiGraphicsExtractor graphics) {
        return frame != null && frame.graphics == graphics;
    }

    public static void extractGui(Runnable extract) {
        Frame previous = deferred;
        deferred = null;
        try {
            extract.run();
            if (deferred != null && deferred.transition != null) {
                deferred.transition.finish(STATES);
            }
        } finally {
            deferred = previous;
        }
    }

    public static void lateLayer(Identifier name, GuiGraphicsExtractor graphics, Runnable render) {
        Frame current = deferred;
        Layer layer = current != null && current.graphics == graphics ? current.plan.layers().get(name) : null;
        if (layer == null) {
            ScaleRuntime.drawHud(graphics, render);
            return;
        }
        var metrics = current.transition == null ? ScaleRuntime.hud(Minecraft.getInstance()) : current.transition.metrics();
        ScaleRuntime.draw(graphics, metrics, () -> {
            String id = layer.id();
            VISIBLE.remove(id);
            renderDeferred(current, layer, render);
            HudLayerBounds state = layer.bounds();
            if (state != null && state.live() == null && !layer.hidden() && previews.contains(id) && editable(id)) {
                HudTransform transform = current.plan.layout().transform(id, BOUNDS, width, height);
                HudMeasurement.opacity(graphics, layer.opacity(), () -> state.preview(extensions.preview(id, graphics, transform, state.source())));
                publish(id, state.previewSource());
            }
        });
    }

    public static Runnable deferSubtitle(GuiGraphicsExtractor graphics, Runnable render) {
        if (!active(graphics)) {
            return render;
        }
        Frame current = frame;
        Layer subtitle = current.plan.layers().get(VanillaGuiLayers.SUBTITLE_OVERLAY);
        return subtitle == null ? render : () -> renderDeferred(current, subtitle, render);
    }

    private static void renderDeferred(Frame current, Layer layer, Runnable render) {
        Frame previous = frame;
        frame = current;
        try {
            render(layer, render);
            if (layer.bounds() != null && !FULL_SCREEN.contains(layer.id())) {
                publish(layer.id(), layer.bounds().source());
            }
        } finally {
            frame = previous;
        }
    }

    public static void render(Identifier name, Runnable render) {
        Layer layer = frame.plan.layers().get(name);
        if (layer != null) {
            render(layer, render);
        } else if (extensions.isContainer(name)) {
            frame.container = name;
            try {
                HudMeasurement.apply(frame.graphics, HudTransform.IDENTITY, render, false, false);
            } finally {
                frame.container = null;
            }
        } else {
            render.run();
        }
    }

    public static void renderElement(Identifier element, GuiGraphicsExtractor graphics, Runnable render) {
        if (frame == null && graphics != null) {
            HudMeasurement.apply(graphics, HudTransform.IDENTITY, render, false, true);
            return;
        }
        if (!active(graphics) || frame.container == null || element == null) {
            render.run();
            return;
        }
        Layer layer = frame.plan.layers().get(element);
        Identifier container = frame.container;
        // 只有容器直接调用的声明元素才可变换，避免嵌套调用重复应用父级变换。
        frame.container = null;
        try {
            if (layer != null && container.equals(layer.container())) {
                render(layer, render);
            } else {
                HudMeasurement.apply(graphics, HudTransform.IDENTITY, render, false, true);
            }
        } finally {
            frame.container = container;
        }
    }

    private static void render(Layer layer, Runnable render) {
        Plan current = frame.plan;
        HudTransform transform = current.layout().transform(layer.id(), BOUNDS, width, height, current.transforms());
        if (frame.transition != null) {
            HudTransition.Appearance appearance = frame.transition.appearance(layer.id(), transform, BOUNDS, STATES);
            HudMeasurement.opacity(frame.graphics, appearance.opacity(), () -> draw(layer, appearance.transform(), render));
        } else if (layer.hidden() && layer.bounds() != null && HudCapture.targets(layer.id())) {
            measured(layer, HudMeasurement.captureHidden(frame.graphics, transform, render, layer.container() != null), true);
        } else if (layer.hidden()) {
            HudMeasurement.hide(frame.graphics, () -> draw(layer, transform, render));
        } else if (layer.opacity() < 1) {
            HudMeasurement.opacity(frame.graphics, layer.opacity(), () -> draw(layer, transform, render));
        } else {
            draw(layer, transform, render);
        }
    }

    private static void draw(Layer layer, HudTransform transform, Runnable render) {
        Plan current = frame.plan;
        HudLayerBounds state = layer.bounds();
        boolean measuring = state != null && (current.inspecting() || !state.trusted());
        if (!measuring && layer.container() == null) {
            HudMeasurement.transform(frame.graphics, transform, render);
            return;
        }
        HudMeasurement measurement = HudMeasurement.apply(frame.graphics, transform, render, measuring, layer.container() != null);
        if (measuring) {
            measured(layer, measurement, false);
        }
    }

    private static void measured(Layer layer, HudMeasurement measurement, boolean captureHidden) {
        String id = layer.id();
        HudLayerBounds state = layer.bounds();
        HudBox measured = measurement.bounds();
        if (measured == null) {
            return;
        }
        if (!state.trusted() && measurement.fullScreen()) {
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
        if (!layer.hidden() && measurement.onScreen()) {
            VISIBLE.add(id);
        }
        if (HudCapture.active() && (!layer.hidden() || captureHidden)) {
            HudBox raw = state.capture(measured);
            if (captureHidden || displayed(id)) {
                HudCapture.record(id, raw);
            }
        }
        state.measured(VanillaHudBounds.stabilize(id, measured, width, height));
    }
}
