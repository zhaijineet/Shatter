package net.zhaiji.shatter.client.scale;

import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudRuntime;
import net.zhaiji.shatter.config.ShatterClientConfig;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ScaleRules {
    private static final ClassValue<ScreenIdentity> SCREENS = new ClassValue<>() {
        @Override
        protected ScreenIdentity computeValue(Class<?> type) {
            return ScreenIdentity.of(type, Screen.class, owner(type.getModule()), ChatScreen.class.isAssignableFrom(type));
        }
    };
    private static volatile RuleSet rules = new RuleSet(List.of());

    private ScaleRules() {
    }

    public static void reload() {
        rules = new RuleSet(ShatterClientConfig.SPEC.isLoaded() ? ShatterClientConfig.SCREEN_SCALES.get() : List.of());
        HudRuntime.reload();
    }

    public static void initializeHud(int vanillaOption) {
        if (hudSize() == -1) {
            setHudSize(vanillaOption);
        }
    }

    public static int hudSize() {
        return ShatterClientConfig.SPEC.isLoaded() ? ShatterClientConfig.HUD_SIZE.get() : -1;
    }

    public static void setHudSize(int value) {
        save(Map.of(), value);
    }

    public static double hudMultiplier() {
        return multiplier(ShatterClientConfig.IN_GAME_SCALE);
    }

    public static double screenMultiplier(Screen screen) {
        RuleSet current = rules;
        String key = current.match(identity(screen), null);
        return value(current, key);
    }

    public static boolean hasRule(Screen screen) {
        ScreenIdentity identity = identity(screen);
        return !rules.match(identity, null).equals(identity.fallback());
    }

    public static List<String> targets(Screen screen) {
        return rules.targets(identity(screen));
    }

    public static ScaleDraft draft(@Nullable Screen parent, int guiSize) {
        ScreenIdentity screen = identity(parent);
        return new ScaleDraft(screen, rules, multiplier(ShatterClientConfig.GUI_SCALE), hudMultiplier(), guiSize, hudSize());
    }

    public static String match(Screen screen) {
        return rules.match(identity(screen), null);
    }

    public static double value(String key) {
        return value(rules, key);
    }

    public static double inherited(Screen screen, String key) {
        RuleSet current = rules;
        String inherited = current.match(identity(screen), key);
        return inherited.equals(key) ? 1.0 : value(current, inherited);
    }

    public static void save(ScaleDraft draft) {
        save(draft.changes(), draft.hudSizeChanged() ? draft.size(true) : -1);
    }

    public static boolean saveLayout(HudLayout layout) {
        if (!ShatterClientConfig.SPEC.isLoaded()) {
            return false;
        }
        List<String> entries = layout.entries();
        boolean changed = !entries.equals(ShatterClientConfig.HUD_LAYOUT.get());
        if (changed) {
            ShatterClientConfig.HUD_LAYOUT.set(entries);
        }
        if (layout.snapping() != ShatterClientConfig.HUD_SNAP.get()) {
            ShatterClientConfig.HUD_SNAP.set(layout.snapping());
            changed = true;
        }
        if (changed) {
            ShatterClientConfig.SPEC.save();
        }
        return true;
    }

    public static void save(String key, Double multiplier) {
        if (multiplier == null || RuleSet.validMultiplier(multiplier)) {
            save(Collections.singletonMap(key, multiplier == null ? null : new ScaleValue(multiplier)), -1);
        }
    }

    private static void save(Map<String, ScaleValue> changes, int newHudSize) {
        if (!ShatterClientConfig.SPEC.isLoaded() || changes.isEmpty() && newHudSize < 0) {
            return;
        }
        Map<String, ScaleValue> overrides = new LinkedHashMap<>(changes);
        boolean changed = applyGlobal(overrides, "gui", ShatterClientConfig.GUI_SCALE);
        changed |= applyGlobal(overrides, "hud", ShatterClientConfig.IN_GAME_SCALE);
        if (!overrides.isEmpty()) {
            List<? extends String> entries = ShatterClientConfig.SCREEN_SCALES.get();
            List<String> updated = RuleSet.edit(entries, overrides);
            if (!updated.equals(entries)) {
                ShatterClientConfig.SCREEN_SCALES.set(updated);
                changed = true;
            }
        }
        if (newHudSize >= 0 && newHudSize != hudSize()) {
            ShatterClientConfig.HUD_SIZE.set(newHudSize);
            changed = true;
        }
        if (changed) {
            // FML在保存时同步派发Reloading，由配置监听器统一刷新规则。
            ShatterClientConfig.SPEC.save();
        }
    }

    private static boolean applyGlobal(Map<String, ScaleValue> changes, String key, ModConfigSpec.DoubleValue option) {
        if (!changes.containsKey(key)) {
            return false;
        }
        ScaleValue scale = changes.remove(key);
        double value = scale == null ? option.getDefault() : scale.multiplier();
        if (option.get() == value) {
            return false;
        }
        option.set(value);
        return true;
    }

    private static double value(RuleSet current, String key) {
        return switch (key) {
            case "hud" -> hudMultiplier();
            case "gui" -> multiplier(ShatterClientConfig.GUI_SCALE);
            default -> {
                ScaleValue scale = current.override(key);
                if (scale == null) {
                    yield Double.NaN;
                }
                yield scale.global() ? multiplier(ShatterClientConfig.GUI_SCALE) : scale.multiplier();
            }
        };
    }

    private static double multiplier(ModConfigSpec.DoubleValue value) {
        double multiplier = ShatterClientConfig.SPEC.isLoaded() ? value.get() : value.getDefault();
        return RuleSet.validMultiplier(multiplier) ? multiplier : value.getDefault();
    }

    private static ScreenIdentity identity(Screen screen) {
        return screen == null ? ScreenIdentity.HUD : SCREENS.get(screen.getClass());
    }

    private static String owner(Module module) {
        if (!module.isNamed() || module.getLayer() != ScaleRules.class.getModule().getLayer()) {
            return null;
        }
        String owner = null;
        for (IModFileInfo file : ModList.get().getModFiles()) {
            if (file.getMods().isEmpty() || !module.getName().equals(file.moduleName())) {
                continue;
            }
            if (owner != null || file.getMods().size() != 1) {
                return null;
            }
            owner = file.getMods().getFirst().getModId();
        }
        return owner;
    }
}
