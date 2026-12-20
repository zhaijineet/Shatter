package net.zhaiji.shatter.client.hud;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.zhaiji.shatter.client.hud.HudConditions.Rule;
import net.zhaiji.shatter.client.hud.HudConditions.Type;
import net.zhaiji.shatter.client.hud.HudProfileFiles.Entry;
import net.zhaiji.shatter.client.hud.HudProfileFiles.Index;
import net.zhaiji.shatter.client.hud.HudProfileFiles.Shared;

import javax.annotation.Nullable;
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
    public static final int MAX_PROFILES = 64;
    public static final int MAX_RULES = 128;
    public static final int SLOT_COUNT = 10;
    private static final System.Logger LOGGER = System.getLogger(HudProfiles.class.getName());
    private static final HudProfile FALLBACK = new HudProfile(new UUID(0, 0).toString(), "Default", HudLayout.DEFAULT, HudProfile.DEFAULT_MULTIPLIER);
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
                Entry initial = new Entry(FALLBACK.id(), UUID.randomUUID().toString(), FALLBACK.multiplier(), 1);
                publishSnapshot(FALLBACK, new Index(1, List.of(initial), FALLBACK.id(), null, List.of(), 10));
                PROFILES.put(FALLBACK.id(), FALLBACK);
            } else {
                for (Entry entry : index.profiles()) {
                    PROFILES.put(entry.id(), files.load(entry));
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

    public static boolean hasInitialName(HudProfile profile) {
        return FALLBACK.id().equals(profile.id()) && FALLBACK.name().equals(profile.name());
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

    public static boolean hasEnabledRules() {
        return rules().stream().anyMatch(Rule::enabled);
    }

    public static int debounce() {
        return writable() ? index.debounce() : 10;
    }

    public static int slot(String id) {
        if (writable()) {
            for (Entry entry : index.profiles()) {
                if (entry.id().equals(id)) {
                    return entry.slot();
                }
            }
        }
        return -1;
    }

    public static String slotId(int slot) {
        if (writable() && slot >= 0 && slot < SLOT_COUNT) {
            for (Entry entry : index.profiles()) {
                if (entry.slot() == slot) {
                    return entry.id();
                }
            }
        }
        return null;
    }

    public static void assignSlot(String id, int slot) {
        requireWritable();
        int previous = index.entry(id).slot();
        if (slot == previous) {
            return;
        }
        List<Entry> entries = new ArrayList<>(index.profiles());
        entries.replaceAll(entry -> {
            if (entry.id().equals(id)) {
                return entry.withSlot(slot);
            }
            return slot != -1 && entry.slot() == slot ? entry.withSlot(previous) : entry;
        });
        update(index.withProfiles(entries));
    }

    private static int freeSlot() {
        for (int number = 1; number <= SLOT_COUNT; number++) {
            int slot = number % SLOT_COUNT;
            if (slotId(slot) == null) {
                return slot;
            }
        }
        return -1;
    }

    public static String adjacentId(int direction) {
        if (!writable()) {
            return current.id();
        }
        List<Entry> entries = index.profiles();
        int position = entries.indexOf(index.entry(current.id()));
        return entries.get(Math.floorMod(position + Integer.signum(direction), entries.size())).id();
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

    public static boolean saveMultiplier(double multiplier) {
        return saveCurrent(current.layout(), multiplier);
    }

    public static boolean saveCurrent(HudLayout layout, double multiplier) {
        return layout != null && saveMultipliers(Map.of(current.id(), multiplier), layout);
    }

    public static boolean saveMultipliers(Map<String, Double> multipliers) {
        return saveMultipliers(multipliers, null);
    }

    /**
     * 将整批缩放与可选的当前布局一次提交，失败时调用方可用原草稿重试。
     */
    public static boolean saveMultipliers(Map<String, Double> multipliers, @Nullable HudLayout layout) {
        if (multipliers == null) {
            return false;
        }
        if (multipliers.isEmpty() && layout == null) {
            return true;
        }
        if (!writable() || multipliers.size() > PROFILES.size()) {
            return false;
        }
        try {
            Map<String, HudProfile> changes = new LinkedHashMap<>();
            for (var change : multipliers.entrySet()) {
                if (change.getValue() == null || !PROFILES.containsKey(change.getKey())) {
                    return false;
                }
                HudProfile previous = profile(change.getKey());
                double multiplier = change.getValue();
                if (previous.multiplier() != multiplier) {
                    changes.put(previous.id(), new HudProfile(previous.id(), previous.name(), previous.layout(), multiplier));
                }
            }
            HudProfile snapshot = null;
            if (layout != null && !layout.equals(current.layout())) {
                double multiplier = changes.getOrDefault(current.id(), current).multiplier();
                snapshot = new HudProfile(current.id(), current.name(), layout, multiplier);
                changes.put(current.id(), snapshot);
            }
            if (!changes.isEmpty()) {
                writeChanges(changes, snapshot);
            }
            return true;
        } catch (RuntimeException failure) {
            LOGGER.log(System.Logger.Level.ERROR, "Cannot save HUD profiles", failure);
            return false;
        }
    }

    private static void writeChanges(Map<String, HudProfile> changes, @Nullable HudProfile snapshot) {
        List<Entry> entries = new ArrayList<>(index.profiles());
        entries.replaceAll(entry -> {
            HudProfile changed = changes.get(entry.id());
            if (changed == null) {
                return entry;
            }
            files.verify(entry, profile(entry.id()));
            String snapshotId = changed == snapshot ? UUID.randomUUID().toString() : entry.snapshotId();
            return new Entry(entry.id(), snapshotId, changed.multiplier(), entry.slot());
        });
        Index updated = index.withProfiles(entries);
        if (snapshot == null) {
            update(updated);
        } else {
            String previous = index.entry(snapshot.id()).snapshotId();
            publishSnapshot(snapshot, updated);
            files.discard(previous);
        }
        PROFILES.putAll(changes);
        current = profile(current.id());
    }

    public static HudProfile create(String name) {
        return create(name, HudLayout.DEFAULT, HudProfile.DEFAULT_MULTIPLIER);
    }

    public static HudProfile copy(String id, String name) {
        HudProfile source = profile(id);
        return create(name, source.layout(), source.multiplier());
    }

    private static HudProfile create(String name, HudLayout layout, double multiplier) {
        requireWritable();
        HudProfile profile = new HudProfile(UUID.randomUUID().toString(), name, layout, multiplier);
        List<Entry> entries = new ArrayList<>(index.profiles());
        entries.add(new Entry(profile.id(), profile.id(), multiplier, freeSlot()));
        publishSnapshot(profile, index.withProfiles(entries));
        PROFILES.put(profile.id(), profile);
        return profile;
    }

    // 快照先写新文件，原子替换索引时布局与缩放一起生效。
    private static void publishSnapshot(HudProfile profile, Index updated) {
        String snapshot = updated.entry(profile.id()).snapshotId();
        files.save(snapshot, profile);
        try {
            update(updated);
        } catch (RuntimeException failure) {
            files.discard(snapshot);
            throw failure;
        }
    }

    private static HudProfile replace(HudProfile updated) {
        requireWritable();
        HudProfile previous = profile(updated.id());
        if (previous.equals(updated)) {
            return previous;
        }
        boolean sameSnapshot = previous.name().equals(updated.name()) && previous.layout().equals(updated.layout());
        writeChanges(Map.of(updated.id(), updated), sameSnapshot ? null : updated);
        return updated;
    }

    public static void rename(String id, String name) {
        HudProfile profile = profile(id);
        replace(new HudProfile(id, name, profile.layout(), profile.multiplier()));
    }

    public static void setMultiplier(String id, double multiplier) {
        HudProfile profile = profile(id);
        replace(new HudProfile(id, profile.name(), profile.layout(), multiplier));
    }

    public static void delete(String id) {
        requireWritable();
        if (PROFILES.size() == 1) {
            throw new IllegalStateException("Cannot delete the last HUD profile");
        }
        Entry removed = index.entry(id);
        files.verify(removed, profile(id));
        List<Entry> remaining = index.profiles().stream().filter(entry -> !entry.id().equals(id)).toList();
        List<Rule> rules = rules().stream().filter(rule -> !rule.profileId().equals(id)).toList();
        update(new Index(1, remaining, defaultId().equals(id) ? remaining.getFirst().id() : defaultId(),
                id.equals(pinnedId()) ? null : pinnedId(), rules, debounce()));
        PROFILES.remove(id);
        if (current.id().equals(id)) {
            current = profile(defaultId());
        }
        files.discard(removed.snapshotId());
    }

    public static void setDefault(String id) {
        requireWritable();
        boolean usingDefault = pinnedId() == null && current.id().equals(defaultId());
        update(new Index(1, index.profiles(), id, pinnedId(), rules(), debounce()));
        if (usingDefault) {
            current = profile(id);
        }
    }

    public static boolean wouldChangeSelection(String id) {
        return !id.equals(current.id()) || !id.equals(pinnedId()) && (hasEnabledRules() || !id.equals(defaultId()));
    }

    public static void use(String id) {
        if (id == null) {
            throw new IllegalArgumentException("Missing HUD profile");
        }
        select(id);
    }

    public static void select(String id) {
        requireWritable();
        HudProfile selected = profile(id == null ? defaultId() : id);
        update(new Index(1, index.profiles(), defaultId(), id, rules(), debounce()));
        current = selected;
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
        return HudProfileFiles.encode(profile.name(), layout, includeMultiplier ? profile.multiplier() : null);
    }

    public static void exportFile(String json) {
        requireWritable();
        HudProfileFiles.decode(json);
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
        Shared incoming = HudProfileFiles.decode(json);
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
        double fallback = mode == Mode.NEW ? HudProfile.DEFAULT_MULTIPLIER : target.multiplier();
        double multiplier = preview.multiplier() == null ? fallback : preview.multiplier();
        if (mode == Mode.NEW) {
            return create(preview.name(), layout, multiplier);
        }
        if (mode == Mode.MERGE) {
            layout = HudLayoutJson.merge(target.layout(), layout);
        }
        return replace(new HudProfile(targetId, target.name(), layout, multiplier));
    }
}
