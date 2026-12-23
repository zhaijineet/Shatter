package net.zhaiji.shatter.client.scale;

import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.zhaiji.shatter.Shatter;
import net.zhaiji.shatter.client.hud.HudLayout;
import net.zhaiji.shatter.client.hud.HudProfiles;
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
    }

    public static void initializeHud(int vanillaOption) {
        if (hudSize() == -1) {
            setHudSize(vanillaOption);
        }
    }

    public static int hudSize() {
        return ShatterClientConfig.SPEC.isLoaded() ? ShatterClientConfig.HUD_SIZE.get() : -1;
    }

    public static boolean setHudSize(int value) {
        if (value < -1 || !ShatterClientConfig.SPEC.isLoaded()) {
            return false;
        }
        int previous = hudSize();
        if (value == previous) {
            return true;
        }
        try {
            ShatterClientConfig.HUD_SIZE.set(value);
            ShatterClientConfig.SPEC.save();
            return true;
        } catch (RuntimeException failure) {
            Shatter.LOGGER.error("Could not save HUD size", failure);
            ShatterClientConfig.HUD_SIZE.set(previous);
            return false;
        }
    }

    public static double hudMultiplier() {
        return HudProfiles.current().multiplier();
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
        return new ScaleDraft(identity(parent), rules, multiplier(ShatterClientConfig.GUI_SCALE), hudMultiplier(), guiSize, hudSize());
    }

    public static ScaleDraft hudDraft(int guiSize, int hudSize, double hudMultiplier) {
        return new ScaleDraft(ScreenIdentity.HUD, rules, multiplier(ShatterClientConfig.GUI_SCALE), hudMultiplier, guiSize, hudSize);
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

    public static boolean save(ScaleDraft draft) {
        return !draft.targets().contains("hud") && save(draft.changes());
    }

    public static boolean saveLayout(String id, HudLayout layout) {
        return ShatterClientConfig.SPEC.isLoaded() && HudProfiles.saveLayout(id, layout);
    }

    public static void save(String key, Double multiplier) {
        if (!"hud".equals(key) && (multiplier == null || RuleSet.validMultiplier(multiplier))) {
            save(Collections.singletonMap(key, multiplier == null ? null : new ScaleValue(multiplier)));
        }
    }

    private static boolean save(Map<String, ScaleValue> changes) {
        if (!ShatterClientConfig.SPEC.isLoaded()) {
            return false;
        }
        if (changes.isEmpty()) {
            return true;
        }
        double previousGui = ShatterClientConfig.GUI_SCALE.get();
        var previousEntries = ShatterClientConfig.SCREEN_SCALES.get();
        try {
            apply(new LinkedHashMap<>(changes));
            return true;
        } catch (RuntimeException failure) {
            Shatter.LOGGER.error("Could not save GUI scale configuration", failure);
            ShatterClientConfig.GUI_SCALE.set(previousGui);
            ShatterClientConfig.SCREEN_SCALES.set(previousEntries);
            reload();
            return false;
        }
    }

    private static void apply(Map<String, ScaleValue> overrides) {
        boolean changed = applyGlobal(overrides, "gui", ShatterClientConfig.GUI_SCALE);
        if (!overrides.isEmpty()) {
            List<? extends String> entries = ShatterClientConfig.SCREEN_SCALES.get();
            List<String> updated = RuleSet.edit(entries, overrides);
            if (!updated.equals(entries)) {
                ShatterClientConfig.SCREEN_SCALES.set(updated);
                changed = true;
            }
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
