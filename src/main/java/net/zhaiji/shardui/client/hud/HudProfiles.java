package net.zhaiji.shardui.client.hud;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.zhaiji.shardui.client.hud.HudConditions.Rule;
import net.zhaiji.shardui.client.hud.HudConditions.Type;
import net.zhaiji.shardui.client.hud.HudProfileFiles.Entry;
import net.zhaiji.shardui.client.hud.HudProfileFiles.Index;
import net.zhaiji.shardui.client.hud.HudProfileFiles.Shared;
import org.jetbrains.annotations.Nullable;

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
    public static final int MIN_DURATION_MILLIS = 50;
    public static final int MAX_DURATION_MILLIS = 1000;
    public static final int DURATION_STEP_MILLIS = 50;
    public static final int DEFAULT_DURATION_MILLIS = 250;

    public enum Effect { NONE, FADE, SMOOTH }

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
            initialize(FMLPaths.CONFIGDIR.get().resolve("shardui/hud"));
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
                publishSnapshot(FALLBACK, new Index(2, List.of(initial), FALLBACK.id(), FALLBACK.id(), List.of(), 0,
                        false, Effect.NONE, DEFAULT_DURATION_MILLIS));
                PROFILES.put(FALLBACK.id(), FALLBACK);
            } else {
                for (Entry entry : index.profiles()) {
                    PROFILES.put(entry.id(), files.load(entry));
                }
            }
            current = get(automatic() ? defaultId() : pinnedId());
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
                current = get(current.id());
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

    public static boolean automatic() {
        return writable() && index.automatic();
    }

    public static void setAutomatic(boolean automatic) {
        requireWritable();
        if (automatic != index.automatic()) {
            update(index.withSelection(automatic, current.id()));
        }
    }

    public static Effect effect() {
        return writable() ? index.effect() : Effect.NONE;
    }

    public static int durationMillis() {
        return writable() ? index.durationMillis() : DEFAULT_DURATION_MILLIS;
    }

    public static void setEffect(Effect effect, int durationMillis) {
        requireWritable();
        update(index.withEffect(effect, durationMillis));
    }

    public static int debounce() {
        return writable() ? index.debounce() : 0;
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

    @Nullable
    public static Rule matchedRule() {
        return matchedRule(Minecraft.getInstance());
    }

    @Nullable
    private static Rule matchedRule(Minecraft minecraft) {
        if (rules().isEmpty() || minecraft == null || minecraft.player == null
                || minecraft.level == null || minecraft.gameMode == null) {
            return null;
        }
        Type mode = switch (minecraft.gameMode.getPlayerMode()) {
            case SURVIVAL -> Type.SURVIVAL;
            case CREATIVE -> Type.CREATIVE;
            case ADVENTURE -> Type.ADVENTURE;
            case SPECTATOR -> Type.SPECTATOR;
        };
        return HudConditions.match(rules(), mode, minecraft.player.isPassenger(), minecraft.player.isInWater(),
                minecraft.level.dimension().identifier().toString());
    }

    public static boolean tick(Minecraft minecraft, boolean editing) {
        boolean paused = editing || !automatic();
        return applyMatch(paused, paused ? null : matchedRule(minecraft));
    }

    static boolean tick(boolean editing, Type mode, boolean riding, boolean water, String dimension) {
        return applyMatch(editing || !automatic(), HudConditions.match(rules(), mode, riding, water, dimension));
    }

    private static boolean applyMatch(boolean paused, @Nullable Rule rule) {
        if (paused) {
            CONDITIONS.reset();
            return false;
        }
        String target = rule == null ? defaultId() : rule.profileId();
        if (!CONDITIONS.ready(current.id(), target, debounce())) {
            return false;
        }
        current = get(target);
        return true;
    }

    public static boolean saveLayout(HudLayout layout) {
        return saveLayout(current.id(), layout);
    }

    public static boolean saveLayout(String id, HudLayout layout) {
        return layout != null && saveMultipliers(Map.of(), id, layout);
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
        return saveMultipliers(multipliers, current.id(), layout);
    }

    public static boolean saveMultipliers(Map<String, Double> multipliers, String id, @Nullable HudLayout layout) {
        if (multipliers == null) {
            return false;
        }
        if (multipliers.isEmpty() && layout == null) {
            return true;
        }
        if (!writable() || !PROFILES.containsKey(id) || multipliers.size() > PROFILES.size()) {
            return false;
        }
        try {
            Map<String, HudProfile> changes = new LinkedHashMap<>();
            for (var change : multipliers.entrySet()) {
                if (change.getValue() == null || !PROFILES.containsKey(change.getKey())) {
                    return false;
                }
                HudProfile previous = get(change.getKey());
                double multiplier = change.getValue();
                if (previous.multiplier() != multiplier) {
                    changes.put(previous.id(), new HudProfile(previous.id(), previous.name(), previous.layout(), multiplier));
                }
            }
            HudProfile snapshot = null;
            HudProfile target = changes.getOrDefault(id, PROFILES.get(id));
            if (layout != null && !layout.equals(target.layout())) {
                snapshot = new HudProfile(id, target.name(), layout, target.multiplier());
                changes.put(id, snapshot);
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
            files.verify(entry, get(entry.id()));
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
        current = get(current.id());
    }

    public static HudProfile create(String name) {
        return create(name, HudLayout.DEFAULT, HudProfile.DEFAULT_MULTIPLIER);
    }

    public static HudProfile copy(String id, String name) {
        HudProfile source = get(id);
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
        HudProfile previous = get(updated.id());
        if (previous.equals(updated)) {
            return previous;
        }
        boolean sameSnapshot = previous.name().equals(updated.name()) && previous.layout().equals(updated.layout());
        writeChanges(Map.of(updated.id(), updated), sameSnapshot ? null : updated);
        return updated;
    }

    public static void rename(String id, String name) {
        HudProfile profile = get(id);
        replace(new HudProfile(id, name, profile.layout(), profile.multiplier()));
    }

    public static void setMultiplier(String id, double multiplier) {
        HudProfile profile = get(id);
        replace(new HudProfile(id, profile.name(), profile.layout(), multiplier));
    }

    public static void delete(String id) {
        requireWritable();
        if (PROFILES.size() == 1) {
            throw new IllegalStateException("Cannot delete the last HUD profile");
        }
        Entry removed = index.entry(id);
        files.verify(removed, get(id));
        List<Entry> remaining = index.profiles().stream().filter(entry -> !entry.id().equals(id)).toList();
        List<Rule> rules = rules().stream().filter(rule -> !rule.profileId().equals(id)).toList();
        String fallback = defaultId().equals(id) ? remaining.getFirst().id() : defaultId();
        update(new Index(index.version(), remaining, fallback, id.equals(pinnedId()) ? fallback : pinnedId(),
                rules, debounce(), automatic(), effect(), durationMillis()));
        PROFILES.remove(id);
        if (current.id().equals(id)) {
            current = get(defaultId());
        }
        files.discard(removed.snapshotId());
    }

    public static void setDefault(String id) {
        requireWritable();
        update(index.withDefault(id));
    }

    public static boolean wouldChangeSelection(String id) {
        return !automatic() && !current.id().equals(id);
    }

    public static void use(String id) {
        if (id == null) {
            throw new IllegalArgumentException("Missing HUD profile");
        }
        if (!automatic()) {
            select(id);
        }
    }

    public static void select(@Nullable String id) {
        if (id == null) {
            setAutomatic(true);
            return;
        }
        requireWritable();
        HudProfile selected = get(id);
        update(index.withSelection(false, id));
        current = selected;
    }

    public static void setRules(List<Rule> rules, int debounce) {
        requireWritable();
        update(index.withRules(rules, debounce));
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

    public static HudProfile get(String id) {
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
        return HudLayoutJson.ids(get(id).layout());
    }

    public static Set<String> missing(String id) {
        return missing(get(id).layout());
    }

    private static Set<String> missing(HudLayout layout) {
        Set<String> missing = new HashSet<>(HudLayoutJson.ids(layout));
        missing.removeIf(layout::available);
        return Set.copyOf(missing);
    }

    public static void clean(String id) {
        HudProfile profile = get(id);
        Set<String> retained = new HashSet<>(ids(id));
        if (retained.removeAll(missing(id))) {
            replace(new HudProfile(id, profile.name(), HudLayoutJson.retain(profile.layout(), retained), profile.multiplier()));
        }
    }

    public static String exportJson(String id, Set<String> ids, boolean includeMultiplier) {
        HudProfile profile = get(id);
        HudLayout layout = ids == null ? profile.layout() : HudLayoutJson.select(profile.layout(), ids);
        return HudProfileFiles.encode(profile.name(), layout, includeMultiplier ? profile.multiplier() : null);
    }

    public static boolean exportFile(String json, boolean overwrite) {
        requireWritable();
        HudProfileFiles.decode(json);
        return files.exportFile(json, overwrite);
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
        Set<String> conflicts = new HashSet<>(HudLayoutJson.explicitIds(get(targetId).layout()));
        conflicts.retainAll(HudLayoutJson.explicitIds(layout));
        return new Preview(incoming.name(), layout, incoming.multiplier(), Set.copyOf(valid), missing, Set.copyOf(conflicts));
    }

    public static HudProfile apply(Preview preview, String targetId, Mode mode, boolean removeMissing) {
        requireWritable();
        Objects.requireNonNull(mode);
        HudProfile target = get(targetId);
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
