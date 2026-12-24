package net.zhaiji.shardui.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModLoader;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import net.zhaiji.shardui.ShardUI;
import net.zhaiji.shardui.api.client.FollowMode;
import net.zhaiji.shardui.api.client.HudBounds;
import net.zhaiji.shardui.api.client.RegisterHudEvent;
import net.zhaiji.shardui.api.client.RegisterHudEvent.Context;
import net.zhaiji.shardui.api.client.RegisterHudEvent.PreviewContext;
import net.zhaiji.shardui.client.hud.HudRule.Link;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

final class HudExtensions {
    private final RegisterHudEvent.Registrations registrations;
    private final Set<String> internal = new HashSet<>();
    private final Map<String, ResourceLocation> containers = new HashMap<>();
    private final Map<String, Function<Context, HudBounds>> bounds = new HashMap<>();
    private final Map<String, Function<Context, HudBounds>> fallbacks = new HashMap<>();
    private final Map<String, Consumer<PreviewContext>> previews = new HashMap<>();
    private final Set<String> warned = new HashSet<>();
    private final Map<Object, Long> retryAfter = new IdentityHashMap<>();

    HudExtensions() {
        RegisterHudEvent event = new RegisterHudEvent(ShardUI.LOGGER::warn);
        ModLoader.postEvent(event);
        registrations = event.finish();
        registrations.internal().forEach(layer -> internal.add(layer.toString()));
        registrations.bounds().forEach((layer, provider) -> bounds.put(layer.toString(), provider));
        registrations.fallbacks().forEach((layer, provider) -> fallbacks.put(layer.toString(), provider));
        registrations.previews().forEach((layer, renderer) -> previews.put(layer.toString(), renderer));
    }

    void collectElements(Map<ResourceLocation, String> names) {
        containers.clear();
        Set<ResourceLocation> layers = Set.copyOf(names.keySet());
        for (ResourceLocation container : registrations.containers()) {
            if (!layers.contains(container) || registrations.internal().contains(container)) {
                ShardUI.LOGGER.warn("Ignoring unavailable or internal HUD container: {}", container);
            } else {
                names.remove(container);
            }
        }
        registrations.elements().forEach((element, container) -> {
            String id = element.toString();
            if (!registrations.containers().contains(container) || !layers.contains(container) || registrations.internal().contains(container)
                    || layers.contains(element) || registrations.containers().contains(element) || internal(id) || HudLayout.isGroup(id)) {
                ShardUI.LOGGER.warn("Ignoring unavailable or conflicting HUD element: {} in {}", element, container);
                return;
            }
            names.put(element, id);
            containers.put(id, container);
        });
    }

    @Nullable
    ResourceLocation container(String id) {
        return containers.get(id);
    }

    boolean isContainer(ResourceLocation name) {
        return registrations.containers().contains(name);
    }

    void install(Map<ResourceLocation, String> names) {
        Map<String, HudRule> defaults = new HashMap<>();
        registrations.bindings().forEach((layer, binding) -> {
            String id = names.get(layer);
            String parent = names.get(binding.parent());
            if (id == null || parent == null || !HudLayers.editable(id) || !HudLayers.editable(parent)
                    || !(Math.abs(binding.offsetX()) <= HudRule.MAX_OFFSET && Math.abs(binding.offsetY()) <= HudRule.MAX_OFFSET)) {
                ShardUI.LOGGER.warn("Ignoring unavailable or invalid HUD binding: {} -> {}", layer, binding.parent());
                return;
            }
            Link link = binding.mode() == FollowMode.FULL ? Link.FULL : Link.FOLLOW;
            defaults.put(id, new HudRule(HudRule.Anchor.NATIVE, binding.offsetX(), binding.offsetY(), 1, false, link, parent));
        });
        // 先对完整图校验，再统一删除非法路径，避免注册顺序决定保留哪条循环边。
        var rejected = defaults.keySet().stream().filter(id -> HudBindings.depth(defaults, id) > HudBindings.MAX_DEPTH).toList();
        if (!rejected.isEmpty()) {
            ShardUI.LOGGER.warn("Ignoring cyclic or excessively deep HUD bindings: {}", rejected);
            defaults.keySet().removeAll(rejected);
        }
        HudRule.installDefaults(defaults, names.values().stream().filter(HudLayers::editable).toList());
        HudRuntime.bindingsChanged();
    }

    boolean internal(String id) {
        return internal.contains(id);
    }

    boolean known(String id) {
        return containers.containsKey(id) || HudRule.initial(id).link() != Link.NONE || hasBounds(id) || previews.containsKey(id);
    }

    boolean hasBounds(String id) {
        return bounds.containsKey(id) || fallbacks.containsKey(id);
    }

    private boolean paused(Object provider) {
        Long deadline = retryAfter.get(provider);
        if (deadline == null) {
            return false;
        }
        if (Util.getMillis() < deadline) {
            return true;
        }
        retryAfter.remove(provider);
        return false;
    }

    @Nullable
    HudBox bounds(String id, Context context, boolean fallback) {
        var provider = (fallback ? fallbacks : bounds).get(id);
        if (provider == null || paused(provider)) {
            return null;
        }
        try {
            HudBounds box = provider.apply(context);
            if (box == null) {
                return null;
            }
            double right = box.x() + box.width();
            double bottom = box.y() + box.height();
            if (box.x() < right && box.y() < bottom && Math.max(Math.abs(box.x()), Math.abs(right)) <= HudRule.MAX_OFFSET
                    && Math.max(Math.abs(box.y()), Math.abs(bottom)) <= HudRule.MAX_OFFSET) {
                return new HudBox(box.x(), box.y(), right, bottom);
            }
            if (warned.add("invalid:" + id)) {
                ShardUI.LOGGER.warn("Ignoring invalid HUD bounds for {}: {}", id, box);
            }
        } catch (RuntimeException | LinkageError failure) {
            retryAfter.put(provider, Util.getMillis() + 5000);
            if (warned.add((fallback ? "fallback:" : "bounds:") + id)) {
                ShardUI.LOGGER.warn("HUD bounds provider failed for {}", id, failure);
            }
        }
        return null;
    }

    @Nullable
    HudBox preview(String id, GuiGraphics graphics, HudTransform transform, @Nullable HudBox box) {
        var renderer = previews.get(id);
        Minecraft minecraft = Minecraft.getInstance();
        if (renderer == null || minecraft.player == null || paused(renderer)) {
            return null;
        }
        HudBounds source = box == null ? null : HudBounds.of(box.left(), box.top(), box.width(), box.height());
        // 隔离第三方姿态栈，防止异常退出后污染正常HUD及编辑器。
        GuiGraphics sample = new GuiGraphics(minecraft, graphics.bufferSource());
        sample.pose().last().pose().set(graphics.pose().last().pose());
        sample.pose().translate(0, 0, GuiLayerManager.Z_SEPARATION * (minecraft.gui.getLayerCount() - 1) + 1);
        PreviewContext context = new PreviewContext(graphics.guiWidth(), graphics.guiHeight(), minecraft.player, sample, source);
        try {
            return HudMeasurement.draw(sample, transform, () -> renderer.accept(context));
        } catch (RuntimeException | LinkageError failure) {
            retryAfter.put(renderer, Util.getMillis() + 5000);
            RenderSystem.disableScissor();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            if (warned.add("preview:" + id)) {
                ShardUI.LOGGER.warn("HUD preview failed for {}", id, failure);
            }
            return null;
        }
    }
}
