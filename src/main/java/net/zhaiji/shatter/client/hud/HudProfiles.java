package net.zhaiji.shatter.client.hud;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.zhaiji.shatter.client.hud.HudConditions.Rule;
import net.zhaiji.shatter.client.hud.HudConditions.Type;
import net.zhaiji.shatter.client.hud.HudProfileFiles.Index;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class HudProfiles {
    private static final System.Logger LOGGER = System.getLogger(HudProfiles.class.getName());
    private static final HudProfile FALLBACK = new HudProfile(new UUID(0, 0).toString(), "Default", HudLayout.DEFAULT, null);
    private static final HudConditions CONDITIONS = new HudConditions();
    private static final Map<String, HudProfile> PROFILES = new LinkedHashMap<>();
    private static volatile HudProfile current = FALLBACK;
    private static HudProfileFiles files;
    private static HudBindings bindings;
    private static Index index;

    private HudProfiles() {}

    public static void initialize() {
        if (files == null) {
            initialize(FMLPaths.CONFIGDIR.get().resolve("shatter/hud"));
        } else {
            bindingsChanged();
        }
    }

    static void initialize(Path directory) {
        files = new HudProfileFiles(directory);
        bindings = HudRule.defaults();
        CONDITIONS.reset();
        PROFILES.clear();
        try {
            index = files.loadIndex();
            if (index == null) {
                HudProfile initial = new HudProfile(UUID.randomUUID().toString(), FALLBACK.name(), HudLayout.DEFAULT, null);
                add(initial, new Index(1, List.of(initial.id()), initial.id(), null, List.of(), 10));
            } else {
                for (String id : index.profiles()) {
                    PROFILES.put(id, files.load(id));
                }
            }
            current = profile(pinnedId() == null ? defaultId() : pinnedId());
        } catch (IOException | RuntimeException failure) {
            PROFILES.clear();
            index = null;
            current = FALLBACK;
            LOGGER.log(System.Logger.Level.ERROR, "Cannot load HUD profiles; using a read-only default", failure);
        }
    }

    public static void bindingsChanged() {
        if (files == null) {
            initialize();
        } else if (writable() && bindings != HudRule.defaults()) {
            try {
                Map<String, HudProfile> refreshed = new LinkedHashMap<>();
                for (HudProfile profile : PROFILES.values()) {
                    HudLayout layout = HudLayoutJson.read(HudLayoutJson.write(profile.layout()));
                    refreshed.put(profile.id(), new HudProfile(profile.id(), profile.name(), layout, profile.multiplier()));
                }
                PROFILES.putAll(refreshed);
                current = profile(current.id());
                bindings = HudRule.defaults();
            } catch (RuntimeException failure) {
                PROFILES.clear();
                index = null;
                current = FALLBACK;
                LOGGER.log(System.Logger.Level.ERROR, "Cannot refresh HUD bindings; using a read-only default", failure);
            }
        }
    }

    public static boolean writable() {
        return index != null;
    }

    public static HudProfile current() {
        return current;
    }

    public static List<HudProfile> all() {
        return writable() ? List.copyOf(PROFILES.values()) : List.of(FALLBACK);
    }

    public static String defaultId() {
        return writable() ? index.defaultId() : FALLBACK.id();
    }

    public static String pinnedId() {
        return writable() ? index.pinnedId() : null;
    }

    public static List<Rule> rules() {
        return writable() ? index.rules() : List.of();
    }

    public static int debounce() {
        return writable() ? index.debounce() : 10;
    }

    public static boolean tick(Minecraft minecraft, boolean editing) {
        if (editing || pinnedId() != null || rules().isEmpty() || minecraft.player == null
                || minecraft.level == null || minecraft.gameMode == null) {
            return tick(editing, null, false, false, "");
        }
        Type mode = switch (minecraft.gameMode.getPlayerMode()) {
            case SURVIVAL -> Type.SURVIVAL;
            case CREATIVE -> Type.CREATIVE;
            case ADVENTURE -> Type.ADVENTURE;
            case SPECTATOR -> Type.SPECTATOR;
        };
        return tick(false, mode, minecraft.player.isPassenger(), minecraft.player.isInWater(),
                minecraft.level.dimension().location().toString());
    }

    static boolean tick(boolean editing, Type mode, boolean riding, boolean water, String dimension) {
        if (editing || pinnedId() != null) {
            CONDITIONS.reset();
            return false;
        }
        String target = HudConditions.choose(rules(), defaultId(), mode, riding, water, dimension);
        if (!CONDITIONS.ready(current.id(), target, debounce())) {
            return false;
        }
        current = profile(target);
        return true;
    }

    public static boolean saveLayout(HudLayout layout) {
        return saveCurrent(layout, current.multiplier());
    }

    public static boolean saveMultiplier(Double multiplier) {
        return saveCurrent(current.layout(), multiplier);
    }

    public static boolean saveCurrent(HudLayout layout, Double multiplier) {
        if (!writable()) {
            return false;
        }
        try {
            replace(new HudProfile(current.id(), current.name(), layout, multiplier));
            return true;
        } catch (RuntimeException failure) {
            LOGGER.log(System.Logger.Level.ERROR, "Cannot save HUD profile", failure);
            return false;
        }
    }

    public static HudProfile create(String name) {
        return create(name, HudLayout.DEFAULT, null);
    }

    public static HudProfile copy(String id, String name) {
        HudProfile source = profile(id);
        return create(name, source.layout(), source.multiplier());
    }

    private static HudProfile create(String name, HudLayout layout, Double multiplier) {
        requireWritable();
        HudProfile profile = new HudProfile(UUID.randomUUID().toString(), name, layout, multiplier);
        List<String> ids = new ArrayList<>(index.profiles());
        ids.add(profile.id());
        add(profile, new Index(1, ids, defaultId(), pinnedId(), rules(), debounce()));
        return profile;
    }

    // 索引是提交点：先落盘新快照，再发布索引；删除时顺序相反。
    private static void add(HudProfile profile, Index updated) {
        files.save(profile);
        try {
            update(updated);
        } catch (RuntimeException failure) {
            files.discard(profile.id());
            throw failure;
        }
        PROFILES.put(profile.id(), profile);
    }

    private static HudProfile replace(HudProfile updated) {
        requireWritable();
        HudProfile previous = profile(updated.id());
        if (previous.equals(updated)) {
            return previous;
        }
        files.verify(previous);
        files.save(updated);
        PROFILES.put(updated.id(), updated);
        if (current.id().equals(updated.id())) {
            current = updated;
        }
        return updated;
    }

    public static void rename(String id, String name) {
        HudProfile profile = profile(id);
        replace(new HudProfile(id, name, profile.layout(), profile.multiplier()));
    }

    public static void setMultiplier(String id, Double multiplier) {
        HudProfile profile = profile(id);
        replace(new HudProfile(id, profile.name(), profile.layout(), multiplier));
    }

    public static void delete(String id) {
        requireWritable();
        if (PROFILES.size() == 1) {
            throw new IllegalStateException("Cannot delete the last HUD profile");
        }
        files.verify(profile(id));
        List<String> remaining = index.profiles().stream().filter(other -> !other.equals(id)).toList();
        List<Rule> rules = rules().stream().filter(rule -> !rule.profileId().equals(id)).toList();
        update(new Index(1, remaining, defaultId().equals(id) ? remaining.getFirst() : defaultId(),
                id.equals(pinnedId()) ? null : pinnedId(), rules, debounce()));
        PROFILES.remove(id);
        if (current.id().equals(id)) {
            current = profile(defaultId());
        }
        files.discard(id);
    }

    public static void setDefault(String id) {
        requireWritable();
        boolean usingDefault = pinnedId() == null && current.id().equals(defaultId());
        update(new Index(1, index.profiles(), id, pinnedId(), rules(), debounce()));
        if (usingDefault) {
            current = profile(id);
        }
    }

    public static void select(String id) {
        requireWritable();
        update(new Index(1, index.profiles(), defaultId(), id, rules(), debounce()));
        current = profile(id == null ? defaultId() : id);
    }

    public static void setRules(List<Rule> rules, int debounce) {
        requireWritable();
        update(new Index(1, index.profiles(), defaultId(), pinnedId(), rules, debounce));
    }

    private static void update(Index updated) {
        if (!updated.equals(index)) {
            files.saveIndex(index, updated);
            index = updated;
        }
        CONDITIONS.reset();
    }

    private static void requireWritable() {
        if (!writable()) {
            throw new IllegalStateException("HUD profiles are read-only");
        }
    }

    private static HudProfile profile(String id) {
        if (!writable() && FALLBACK.id().equals(id)) {
            return FALLBACK;
        }
        HudProfile profile = PROFILES.get(id);
        if (profile == null) {
            throw new IllegalArgumentException("Unknown HUD profile");
        }
        return profile;
    }

    public static Set<String> ids(String id) {
        return HudLayoutJson.ids(profile(id).layout());
    }

    public static Set<String> missing(String id) {
        return missing(profile(id).layout());
    }

    private static Set<String> missing(HudLayout layout) {
        Set<String> missing = new HashSet<>(HudLayoutJson.ids(layout));
        missing.removeIf(layout::available);
        return Set.copyOf(missing);
    }

    public static void clean(String id) {
        HudProfile profile = profile(id);
        Set<String> retained = new HashSet<>(ids(id));
        if (retained.removeAll(missing(id))) {
            replace(new HudProfile(id, profile.name(), HudLayoutJson.retain(profile.layout(), retained), profile.multiplier()));
        }
    }

    public static String exportJson(String id, Set<String> ids, boolean includeMultiplier) {
        HudProfile profile = profile(id);
        HudLayout layout = ids == null ? profile.layout() : HudLayoutJson.select(profile.layout(), ids);
        return HudProfileFiles.encode(new HudProfile(id, profile.name(), layout, includeMultiplier ? profile.multiplier() : null));
    }

    public static void exportFile(String json) {
        requireWritable();
        HudProfileFiles.decode(FALLBACK.id(), json);
        files.exportFile(json);
    }

    public static String importFile() {
        requireWritable();
        return files.importFile();
    }

    public enum Mode { NEW, MERGE, REPLACE }

    public record Preview(String name, HudLayout layout, Double multiplier, Set<String> valid,
                          Set<String> missing, Set<String> conflicts) {
        public HudLayout retained(boolean removeMissing) {
            return removeMissing && !missing.isEmpty() ? HudLayoutJson.retain(layout, valid) : layout;
        }
    }

    public static Preview preview(String json, String targetId) {
        HudProfile incoming = HudProfileFiles.decode(FALLBACK.id(), json);
        HudLayout layout = incoming.layout();
        Set<String> missing = missing(layout);
        Set<String> valid = new HashSet<>(HudLayoutJson.ids(layout));
        valid.removeAll(missing);
        Set<String> conflicts = new HashSet<>(HudLayoutJson.explicitIds(profile(targetId).layout()));
        conflicts.retainAll(HudLayoutJson.explicitIds(layout));
        return new Preview(incoming.name(), layout, incoming.multiplier(), Set.copyOf(valid), missing, Set.copyOf(conflicts));
    }

    public static HudProfile apply(Preview preview, String targetId, Mode mode, boolean removeMissing) {
        requireWritable();
        Objects.requireNonNull(mode);
        HudProfile target = profile(targetId);
        HudLayout layout = preview.retained(removeMissing);
        Double multiplier = preview.multiplier();
        if (mode == Mode.NEW) {
            return create(preview.name(), layout, multiplier);
        }
        if (mode == Mode.MERGE) {
            layout = HudLayoutJson.merge(target.layout(), layout);
            if (multiplier == null) {
                multiplier = target.multiplier();
            }
        }
        return replace(new HudProfile(targetId, target.name(), layout, multiplier));
    }
}
