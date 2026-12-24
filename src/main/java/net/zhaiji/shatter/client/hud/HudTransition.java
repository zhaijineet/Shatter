package net.zhaiji.shatter.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Util;
import net.zhaiji.shatter.client.hud.HudProfiles.Effect;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 只记录预设切换时的屏幕变换，不重放图层，也不保留游戏内容。
 */
public final class HudTransition {
    public record Appearance(HudTransform transform, double opacity) {}

    private static HudTransition active;
    private final WeakReference<ClientLevel> level;
    private final HudProfile source;
    private final HudProfile target;
    private final GuiMetrics sourceMetrics;
    private final GuiMetrics targetMetrics;
    private final Effect effect;
    private final int duration;
    private final Map<String, Appearance> interrupted;
    private final Map<String, Appearance> displayed = new HashMap<>();
    private final Map<String, HudTransform> transforms = new HashMap<>();
    private final Map<String, HudBox> sourceBounds = new HashMap<>();
    private final Map<String, String> projectionAnchors = new HashMap<>();
    private final Set<String> absent = new HashSet<>();
    private long started = -1;
    private double progress;

    HudTransition(@Nullable ClientLevel level, HudProfile previous, HudProfile target, GuiMetrics targetMetrics,
                  Effect effect, int duration, @Nullable HudTransition ongoing) {
        this.level = new WeakReference<>(level);
        this.target = target;
        this.targetMetrics = targetMetrics;
        this.effect = effect;
        this.duration = duration;
        if (ongoing != null && ongoing.level.get() == level && ongoing.target.id().equals(previous.id())) {
            // 两次切换之间可能根本没画过一帧，不能把中间预设当成已经显示的画面。
            boolean atSource = ongoing.started < 0 || ongoing.firstProjection();
            source = atSource ? ongoing.source : previous;
            sourceMetrics = atSource ? ongoing.sourceMetrics : ongoing.targetMetrics;
            interrupted = atSource ? ongoing.interrupted : ongoing.displayed;
        } else {
            source = previous;
            sourceMetrics = previous.multiplier() == target.multiplier() ? targetMetrics : new GuiMetrics(
                    targetMetrics.framebufferWidth(), targetMetrics.framebufferHeight(), targetMetrics.scale() / target.multiplier() * previous.multiplier());
            interrupted = Map.of();
        }
    }

    public static void switched(HudProfile previous) {
        HudProfile current = HudProfiles.current();
        if (previous.id().equals(current.id())) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (HudProfiles.effect() == Effect.NONE || HudProfiles.durationMillis() <= 0 || !playing(minecraft)) {
            active = null;
            return;
        }
        active = new HudTransition(minecraft.level, previous, current, ScaleRuntime.hud(minecraft),
                HudProfiles.effect(), HudProfiles.durationMillis(), active);
    }

    private static boolean playing(Minecraft minecraft) {
        return minecraft.level != null && minecraft.player != null && minecraft.screen == null && minecraft.getOverlay() == null
                && !minecraft.options.hideGui && !HudCapture.active();
    }

    @Nullable
    static HudTransition frame() {
        if (active == null) {
            return null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (!playing(minecraft) || active.level.get() != minecraft.level || active.target != HudProfiles.current()
                || !active.targetMetrics.equals(ScaleRuntime.hud(minecraft))) {
            active = null;
            return null;
        }
        if (!active.advance(Util.getMillis())) {
            active = null;
        }
        return active;
    }

    boolean advance(long now) {
        if (started < 0) {
            started = now;
        }
        progress = Math.max(0, (now - started) / (double) duration);
        return progress < 1;
    }

    private boolean firstProjection() {
        return progress == 0 && !sourceMetrics.equals(targetMetrics);
    }

    GuiMetrics metrics() {
        return firstProjection() ? sourceMetrics : targetMetrics;
    }

    HudLayout layout() {
        return firstProjection() ? source.layout() : target.layout();
    }

    void finish(Map<String, HudLayerBounds> states) {
        if (progress == 0) {
            states.forEach((id, state) -> {
                if (firstProjection() && state.projectionAnchor() != null) {
                    sourceBounds.put(id, state.projectionAnchor());
                }
                // 切换开始时没有绘制的原版图层，稍后自然出现时直接使用目标布局。
                if (id.startsWith("minecraft:") && state.live() == null && !source.layout().hidden(id)
                        && !target.layout().hidden(id) && !interrupted.containsKey(id)) {
                    absent.add(id);
                }
            });
        }
        if (sourceMetrics.equals(targetMetrics)) {
            transforms.clear();
        }
    }

    Appearance appearance(String id, HudTransform transform, Map<String, HudBox> bounds, Map<String, HudLayerBounds> states) {
        Appearance previous = interrupted.get(id);
        if (firstProjection()) {
            transforms.put(id, transform);
            return previous == null ? appearance(source.layout(), id, transform) : previous;
        }
        Appearance destination = appearance(target.layout(), id, transform);
        if (absent.contains(id)) {
            displayed.put(id, destination);
            return destination;
        }
        boolean rescaled = !sourceMetrics.equals(targetMetrics);
        String anchor = rescaled ? projectionAnchor(id, states) : null;
        if (previous == null) {
            HudTransform original = anchor != null
                    ? source.layout().transform(id, sourceBounds, sourceMetrics.width(), sourceMetrics.height(), transforms)
                    : source.layout().transform(id, bounds, targetMetrics.width(), targetMetrics.height(), rescaled ? null : transforms);
            previous = appearance(source.layout(), id, original);
        }
        if (anchor != null) {
            previous = reproject(previous, sourceMetrics.scale() / targetMetrics.scale(), sourceBounds.get(anchor), states.get(anchor).projectionAnchor());
        }
        Appearance result = interpolate(effect, progress, previous, destination);
        displayed.put(id, result);
        return result;
    }

    @Nullable
    private String projectionAnchor(String id, Map<String, HudLayerBounds> states) {
        // 首次进入目标投影就固定支点；没有成对支点时只插值局部变换，不因下一帧测量完成而跳回源位置。
        String anchor = projectionAnchors.getOrDefault(id, id);
        if (anchor == null) {
            return null;
        }
        while (true) {
            HudLayerBounds state = states.get(anchor);
            if (state != null && state.projectionAnchor() != null && sourceBounds.containsKey(anchor)) {
                if (!anchor.equals(id)) {
                    projectionAnchors.put(id, anchor);
                }
                return anchor;
            }
            HudRule rule = source.layout().effective(anchor);
            if (rule.link() != HudRule.Link.FULL) {
                projectionAnchors.put(id, null);
                return null;
            }
            anchor = rule.parent();
        }
    }

    private static Appearance appearance(HudLayout layout, String id, HudTransform transform) {
        return new Appearance(transform, layout.hidden(id) ? 0 : layout.opacity(id));
    }

    static Appearance reproject(Appearance source, double ratio, HudBox original, HudBox current) {
        // 新旧GUI投影会使原版重新排版，先对齐原生支点，再将像素距离换到目标投影。
        double horizontal = original.centerX() - current.centerX();
        double vertical = original.centerY() - current.centerY();
        HudTransform transform = source.transform();
        return new Appearance(new HudTransform(transform.scale() * ratio, transform.horizontal(horizontal) * ratio,
                transform.vertical(vertical) * ratio), source.opacity());
    }

    public static Appearance interpolate(Effect effect, double progress, Appearance from, Appearance to) {
        if (effect == Effect.NONE || progress >= 1) {
            return to;
        }
        if (progress <= 0) {
            return from;
        }
        double amount = effect == Effect.SMOOTH ? progress * progress * (3 - 2 * progress) : progress;
        HudTransform start = from.transform();
        HudTransform end = to.transform();
        double opacity = mix(from.opacity(), to.opacity(), amount);
        if (from.opacity() == 0 || to.opacity() == 0 || same(start, end)) {
            return new Appearance(to.opacity() == 0 ? start : end, opacity);
        }
        if (effect == Effect.FADE) {
            return amount < 0.5 ? new Appearance(start, from.opacity() * (1 - 2 * amount))
                    : new Appearance(end, to.opacity() * (2 * amount - 1));
        }
        return new Appearance(new HudTransform(mix(start.scale(), end.scale(), amount), mix(start.offsetX(), end.offsetX(), amount),
                mix(start.offsetY(), end.offsetY(), amount)), opacity);
    }

    private static boolean same(HudTransform start, HudTransform end) {
        return Math.abs(start.scale() - end.scale()) < 1.0E-9 && Math.abs(start.offsetX() - end.offsetX()) < 1.0E-6
                && Math.abs(start.offsetY() - end.offsetY()) < 1.0E-6;
    }

    private static double mix(double start, double end, double amount) {
        return start + (end - start) * amount;
    }
}
