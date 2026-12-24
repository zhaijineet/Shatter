package net.zhaiji.shatter.api.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 客户端Mod总线在RegisterGuiLayersEvent完成后发布此事件，收集已命名图层的布局默认值。
 * 同一图层的每种声明以首次注册为准；回调在渲染线程按需执行，不应保存上下文或修改游戏状态。
 */
public final class RegisterHudEvent extends Event implements IModBusEvent {
    public record Context(int width, int height, LocalPlayer player) {}

    public record PreviewContext(int width, int height, LocalPlayer player, GuiGraphicsExtractor graphics,
                                 @Nullable HudBounds bounds) {}

    @ApiStatus.Internal
    public record Binding(Identifier parent, FollowMode mode, double offsetX, double offsetY) {}

    private final Map<Identifier, Binding> bindings = new HashMap<>();
    private final Map<Identifier, Function<Context, HudBounds>> bounds = new HashMap<>();
    private final Map<Identifier, Function<Context, HudBounds>> fallbacks = new HashMap<>();
    private final Map<Identifier, Consumer<PreviewContext>> previews = new HashMap<>();
    private final Set<Identifier> internal = new HashSet<>();
    private final Set<Identifier> containers = new HashSet<>();
    private final Map<Identifier, Identifier> elements = new LinkedHashMap<>();
    private final Consumer<String> warning;
    private boolean closed;

    @ApiStatus.Internal
    public RegisterHudEvent(Consumer<String> warning) {
        this.warning = warning;
    }

    /**
     * 注册默认跟随关系，用户可以在编辑器中解除或替换。
     */
    public void registerFollow(Identifier layer, Identifier parent, FollowMode mode) {
        registerFollow(layer, parent, mode, 0, 0);
    }

    /**
     * 指定以HUD逻辑单位表示的中心偏移；完全跟随使用原生位置，偏移必须为零。
     */
    public void registerFollow(Identifier layer, Identifier parent, FollowMode mode, double offsetX, double offsetY) {
        if (parent == null || parent.equals(layer) || mode == null || mode == FollowMode.FULL && (offsetX != 0 || offsetY != 0)) {
            warning.accept("Invalid HUD binding for " + layer + " -> " + parent);
            return;
        }
        register(bindings, layer, new Binding(parent, mode, offsetX, offsetY), "binding");
    }

    /**
     * 注册本帧的可信原始边界，可代替自动测量；返回null表示本帧需要自动测量。
     */
    public void registerBounds(Identifier layer, Function<Context, HudBounds> provider) {
        register(bounds, layer, provider, "bounds");
    }

    /**
     * 注册无真实绘制时使用的预计边界，返回null时回退到历史测量。
     */
    public void registerFallbackBounds(Identifier layer, Function<Context, HudBounds> provider) {
        register(fallbacks, layer, provider, "fallback bounds");
    }

    /**
     * 选中且未测到GuiGraphicsExtractor绘制时按原始坐标绘制示例，布局变换由Shatter应用。
     * 若图层通过原始顶点等其他方式绘制，回调需在真实内容可见时直接返回。
     */
    public void registerPreview(Identifier layer, Consumer<PreviewContext> renderer) {
        register(previews, layer, renderer, "preview");
    }

    /**
     * 将已注册的命名图层声明为纯容器；容器自身不参与编辑、布局变换或捕捉。
     */
    public void registerContainer(Identifier layer) {
        if (closed || layer == null || !containers.add(layer)) {
            warning.accept("Invalid or duplicate HUD container: " + layer);
        }
    }

    /**
     * 在纯容器下登记独立的可编辑元素，用{@link HudElements#render}包裹对应绘制。
     * 元素ID必须全局唯一且不能与真实图层重名，边界、示例和跟随可直接按元素ID注册。
     */
    public void registerElement(Identifier container, Identifier element) {
        if (container == null || container.equals(element)) {
            warning.accept("Invalid HUD element: " + element + " in " + container);
            return;
        }
        register(elements, element, container, "element");
    }

    /**
     * 声明仅用于内部计算、不参与编辑的辅助图层。
     */
    public void registerInternal(Identifier layer) {
        if (closed || layer == null || !internal.add(layer)) {
            warning.accept("Invalid or duplicate internal HUD layer: " + layer);
        }
    }

    private <T> void register(Map<Identifier, T> entries, Identifier layer, T value, String kind) {
        if (closed || layer == null || value == null || entries.putIfAbsent(layer, value) != null) {
            warning.accept("Invalid or duplicate HUD " + kind + ": " + layer);
        }
    }

    @ApiStatus.Internal
    public record Registrations(Map<Identifier, Binding> bindings, Map<Identifier, Function<Context, HudBounds>> bounds,
                                Map<Identifier, Function<Context, HudBounds>> fallbacks,
                                Map<Identifier, Consumer<PreviewContext>> previews, Set<Identifier> internal,
                                Set<Identifier> containers, Map<Identifier, Identifier> elements) {}

    @ApiStatus.Internal
    public Registrations finish() {
        closed = true;
        return new Registrations(Map.copyOf(bindings), Map.copyOf(bounds), Map.copyOf(fallbacks), Map.copyOf(previews),
                Set.copyOf(internal), Set.copyOf(containers), Collections.unmodifiableMap(new LinkedHashMap<>(elements)));
    }
}
