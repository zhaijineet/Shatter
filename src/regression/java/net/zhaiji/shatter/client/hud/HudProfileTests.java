package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudConditions.Rule;
import net.zhaiji.shatter.client.hud.HudConditions.Type;
import net.zhaiji.shatter.client.hud.HudProfiles.Mode;
import net.zhaiji.shatter.client.hud.HudProfiles.Preview;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HudProfileTests {
    private static final String HEALTH = "minecraft:player_health";
    private static final String FOOD = "minecraft:food_level";
    private static final String OPTIONAL = "example:energy";
    private static final String NETHER = "minecraft:the_nether";

    private HudProfileTests() {}

    public static void run() {
        try {
            Path directory = Files.createTempDirectory("shatter-profiles-");
            try {
                HudRule.installDefaults(Map.of(), List.of(HEALTH, FOOD, OPTIONAL));
                HudProfiles.initialize(directory);
                persistence(directory);
                slots(directory);
                multipliers(directory);
                groupSelection();
                sharing(directory);
                conditions(directory);
                failures(directory);
                competingSaves(directory.resolve("first"), directory.resolve("second"));
            } finally {
                HudRule.installDefaults(Map.of());
                try (var paths = Files.walk(directory)) {
                    for (Path file : paths.sorted(Comparator.reverseOrder()).toList()) {
                        Files.delete(file);
                    }
                }
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        System.out.println("Shatter: HUD profile storage, sharing, conditional switching and failure handling passed");
    }

    private static Path snapshot(Path directory, String id) throws IOException {
        String snapshot = new HudProfileFiles(directory).loadIndex().entry(id).snapshotId();
        return directory.resolve(snapshot + ".json");
    }

    private static void persistence(Path directory) throws IOException {
        String original = HudProfiles.current().id();
        check(HudProfiles.current().multiplier() == 1 && HudProfiles.slot(original) == 1);
        check(HudProfiles.adjacentId(-1).equals(original) && HudProfiles.adjacentId(1).equals(original));
        check(HudProfiles.writable() && original.equals(HudProfiles.defaultId()) && HudProfiles.pinnedId() == null);
        check(HudProfiles.hasInitialName(HudProfiles.current()));
        HudProfiles.rename(original, "Renamed");
        check(!HudProfiles.hasInitialName(HudProfiles.current()));
        HudProfiles.rename(original, "Default");
        reject(() -> HudProfiles.delete(original));
        reject(() -> HudProfiles.create(" \t "));
        reject(() -> HudProfiles.create("组".repeat(33)));
        reject(() -> HudProfiles.setMultiplier(original, Double.NaN));
        reject(() -> HudProfiles.select("../other"));
        HudLayout layout = HudLayout.DEFAULT.toggleSnap().toggleHidden(List.of(HEALTH, OPTIONAL));
        check(HudProfiles.saveCurrent(layout, 1.5));
        HudProfile copy = HudProfiles.copy(original, "Default");
        check(!HudProfiles.hasInitialName(copy));
        check(copy.layout().equals(layout) && copy.multiplier() == 1.5 && !copy.id().equals(original));
        check(HudProfiles.current().id().equals(original) && HudProfiles.slot(copy.id()) == 2);
        HudProfiles.rename(copy.id(), "  ../副本  ");
        HudProfiles.setDefault(copy.id());
        Path copied = snapshot(directory, copy.id());
        check(HudProfiles.current().name().equals("../副本") && Files.isRegularFile(copied));
        HudProfiles.select(original);
        HudProfiles.initialize(directory);
        check(HudProfiles.current().id().equals(original) && original.equals(HudProfiles.pinnedId()));
        check(HudProfiles.defaultId().equals(copy.id()) && HudProfiles.current().layout().equals(layout));
        HudProfiles.select(null);
        check(HudProfiles.current().id().equals(copy.id()));
        HudProfiles.delete(copy.id());
        check(HudProfiles.defaultId().equals(original) && HudProfiles.current().id().equals(original));
        check(Files.notExists(copied) && HudProfiles.slotId(2) == null);
    }

    private static void slots(Path directory) {
        String original = HudProfiles.current().id();
        for (int number = 2; number <= 10; number++) {
            HudProfile created = HudProfiles.create("Slot " + number);
            check(HudProfiles.slot(created.id()) == number % 10 && created.id().equals(HudProfiles.slotId(number % 10)));
        }
        HudProfile extra = HudProfiles.copy(original, "Unassigned");
        check(HudProfiles.slot(extra.id()) == -1 && HudProfiles.current().id().equals(original));
        check(HudProfiles.adjacentId(-1).equals(extra.id()));
        HudProfiles.use(extra.id());
        check(HudProfiles.adjacentId(1).equals(original));
        String second = HudProfiles.slotId(2);
        HudProfiles.assignSlot(original, 2);
        check(original.equals(HudProfiles.slotId(2)) && second.equals(HudProfiles.slotId(1)));
        HudProfiles.assignSlot(extra.id(), 1);
        check(HudProfiles.slot(second) == -1 && extra.id().equals(HudProfiles.slotId(1)));
        HudProfiles.assignSlot(original, -1);
        HudProfiles.rename(extra.id(), "Renamed");
        HudProfiles.initialize(directory);
        check(HudProfiles.slot(original) == -1 && HudProfiles.slotId(2) == null && HudProfiles.slot(extra.id()) == 1);
        check(HudProfiles.current().id().equals(extra.id()) && HudProfiles.defaultId().equals(original));
        reject(() -> HudProfiles.assignSlot(original, 10));
        reject(() -> HudProfiles.assignSlot(original, -2));
        reject(() -> HudProfiles.assignSlot("unknown", 1));
        check(HudProfiles.slotId(-1) == null && HudProfiles.slotId(10) == null);
        HudProfiles.delete(extra.id());
        check(HudProfiles.slotId(1) == null && HudProfiles.slot(second) == -1 && HudProfiles.slotId(0) != null);
        check(HudProfiles.slot(HudProfiles.create("Reused").id()) == 1);
        for (HudProfile profile : HudProfiles.all()) {
            if (!profile.id().equals(original)) {
                HudProfiles.delete(profile.id());
            }
        }
        HudProfiles.assignSlot(original, 1);
    }

    private static void multipliers(Path directory) throws IOException {
        HudProfile original = HudProfiles.current();
        HudProfile other = HudProfiles.create("Independent");
        check(other.multiplier() == 1 && HudProfiles.current() == original);
        Map<String, Double> changes = Map.of(original.id(), 0.25, other.id(), 4.0);
        Path index = directory.resolve("index.json");
        Path otherSnapshot = snapshot(directory, other.id());
        String metadata = Files.readString(index);
        String layout = Files.readString(otherSnapshot);
        check(HudProfiles.saveMultipliers(Map.of()));
        check(!HudProfiles.saveMultipliers(Map.of(original.id(), 0.5, other.id(), 4.01)));
        check(!HudProfiles.saveMultipliers(Map.of(original.id(), 0.5, "unknown", 1.0)));
        check(!HudProfiles.saveMultipliers(Collections.singletonMap(original.id(), null)));
        Files.writeString(otherSnapshot, "{broken");
        check(!HudProfiles.saveMultipliers(changes));
        check(Files.readString(index).equals(metadata) && HudProfiles.all().equals(List.of(original, other)));
        Files.writeString(otherSnapshot, layout);
        Files.writeString(index, "{broken");
        check(!HudProfiles.saveMultipliers(changes));
        HudLayout changedLayout = original.layout().toggleSnap();
        check(!HudProfiles.saveMultipliers(changes, changedLayout));
        check(Files.readString(index).equals("{broken") && HudProfiles.current() == original);
        Files.writeString(index, metadata);
        HudProfiles.initialize(directory);
        check(HudProfiles.all().equals(List.of(original, other)) && HudProfiles.saveMultipliers(changes, changedLayout));
        check(HudProfiles.current().multiplier() == 0.25 && HudProfiles.all().getLast().multiplier() == 4);
        HudProfiles.initialize(directory);
        check(HudProfiles.current().multiplier() == 0.25 && HudProfiles.all().getLast().multiplier() == 4);
        check(HudProfiles.current().layout().equals(changedLayout) && HudProfiles.all().getLast().layout().equals(other.layout()));
        check(snapshot(directory, other.id()).equals(otherSnapshot) && Files.readString(otherSnapshot).equals(layout));
        check(HudProfiles.saveMultipliers(Map.of(), original.layout()) && HudProfiles.current().multiplier() == 0.25);
        Path originalSnapshot = snapshot(directory, original.id());
        check(HudProfiles.saveMultipliers(Map.of(original.id(), original.multiplier(), other.id(), 1.0)));
        HudProfiles.initialize(directory);
        check(HudProfiles.all().equals(List.of(original, other)) && originalSnapshot.equals(snapshot(directory, original.id())));
        HudProfiles.delete(other.id());
    }

    private static void groupSelection() {
        HudProfile group = HudProfiles.create("Group");
        HudProfiles.select(group.id());
        HudSpace space = new HudSpace(Map.of(HEALTH, new HudBox(10, 10, 30, 20), FOOD, new HudBox(40, 10, 60, 20)), 120, 80);
        HudLayout layout = HudGroups.create(space, HudLayout.DEFAULT, List.of(HEALTH, FOOD));
        check(HudProfiles.saveLayout(layout));
        reject(() -> HudProfiles.exportJson(group.id(), Set.of(HEALTH), false));
        String json = HudProfiles.exportJson(group.id(), Set.of(HEALTH, FOOD), false);
        check(HudProfiles.preview(json, group.id()).layout().equals(layout));
        HudProfiles.rename(group.id(), "Renamed group");
        HudProfiles.delete(group.id());
    }

    private static void sharing(Path directory) throws IOException {
        HudProfile source = HudProfiles.current();
        String json = HudProfiles.exportJson(source.id(), null, true);
        check(HudProfiles.exportJson(source.id(), null, false).equals(Files.readString(snapshot(directory, source.id()))));
        check(json.contains("\"multiplier\":1.5") && !json.contains("slot") && !json.contains(source.id()));
        HudProfiles.exportFile(json);
        check(HudProfiles.importFile().equals(json));
        HudRule.installDefaults(Map.of(), List.of(HEALTH, FOOD));
        HudProfiles.bindingsChanged();
        check(HudProfiles.missing(source.id()).equals(Set.of(OPTIONAL)));
        HudProfile target = HudProfiles.create("Target");
        HudProfiles.select(target.id());
        check(HudProfiles.saveCurrent(HudLayout.DEFAULT.update(Map.of(HEALTH, HudRule.DEFAULT.offset(7, 0)))
                .toggleHidden(List.of(FOOD)), 0.75));
        HudProfile before = HudProfiles.current();
        Preview preview = HudProfiles.preview(json, target.id());
        check(preview.valid().equals(Set.of(HEALTH)) && preview.missing().equals(Set.of(OPTIONAL)));
        check(preview.conflicts().equals(Set.of(HEALTH)) && HudProfiles.current() == before);
        for (String invalid : List.of("[]", "{}", "[".repeat(20000), " ".repeat(1048577), json + "{}",
                json.replace("\"version\":1", "\"version\":2"), json.replace("\"name\":", "\"name\":\"Extra\",\"name\":"),
                json.replace("\"multiplier\":1.5", "\"multiplier\":1e999"), json.replace("\"multiplier\":1.5", "\"multiplier\":0"),
                json.replace("\"multiplier\":1.5", "\"multiplier\":\"1\""), json.replace("\"name\"", "'name'"))) {
            reject(() -> HudProfiles.preview(invalid, target.id()));
        }
        check(HudProfiles.current() == before && HudProfiles.all().size() == 2);
        HudProfile imported = HudProfiles.apply(preview, target.id(), Mode.NEW, false);
        check(!imported.id().equals(source.id()) && imported.layout().equals(source.layout()) && HudProfiles.current() == before);
        HudProfiles.clean(imported.id());
        check(HudProfiles.ids(imported.id()).equals(Set.of(HEALTH)));
        String partial = HudProfiles.exportJson(source.id(), Set.of(HEALTH), false);
        Preview selected = HudProfiles.preview(partial, target.id());
        check(selected.multiplier() == null && selected.missing().isEmpty());
        HudProfile merged = HudProfiles.apply(selected, target.id(), Mode.MERGE, false);
        check(merged.multiplier() == 0.75 && merged.layout().snapping() && merged.layout().hidden(FOOD));
        check(merged.layout().hidden(HEALTH) && merged.layout().rule(HEALTH).offsetX() == 0);
        HudProfile withoutScale = HudProfiles.apply(selected, target.id(), Mode.NEW, false);
        check(withoutScale.multiplier() == 1.0 && HudProfiles.current() == merged && HudProfiles.slot(withoutScale.id()) == 4);
        HudProfiles.delete(withoutScale.id());
        check(HudProfiles.apply(selected, target.id(), Mode.REPLACE, false).multiplier() == 0.75);
        check(HudProfiles.apply(preview, target.id(), Mode.MERGE, true).multiplier() == 1.5);
        HudProfiles.setMultiplier(target.id(), 0.75);
        HudProfile replaced = HudProfiles.apply(preview, target.id(), Mode.REPLACE, true);
        check(!replaced.layout().snapping() && !replaced.layout().hidden(FOOD) && replaced.multiplier() == 1.5);
        check(replaced.name().equals(target.name()) && HudProfiles.ids(target.id()).equals(Set.of(HEALTH)));
        HudRule.installDefaults(Map.of(), List.of(HEALTH, FOOD, OPTIONAL));
        HudProfiles.bindingsChanged();
        check(HudProfiles.missing(source.id()).isEmpty() && HudProfiles.ids(source.id()).contains(OPTIONAL));
        HudProfiles.select(null);
    }

    private static void conditions(Path directory) throws IOException {
        String fallback = HudProfiles.defaultId();
        String boat = HudProfiles.all().get(1).id();
        String swimming = HudProfiles.all().get(2).id();
        Rule riding = new Rule(boat, Type.RIDING, "", true);
        Rule water = new Rule(swimming, Type.WATER, "", true);
        Rule dimension = new Rule(swimming, Type.DIMENSION, NETHER, true);
        Rule disabled = new Rule(fallback, Type.SURVIVAL, "", false);
        reject(() -> new Rule(boat, Type.DIMENSION, "UpperCase", true));
        reject(() -> HudProfiles.setRules(Collections.nCopies(129, water), 5));
        reject(() -> HudProfiles.setRules(List.of(riding), -1));
        for (Type mode : List.of(Type.SURVIVAL, Type.CREATIVE, Type.ADVENTURE, Type.SPECTATOR)) {
            Rule rule = new Rule(boat, mode, "", true);
            check(HudConditions.choose(List.of(rule), fallback, mode, false, false, "").equals(boat));
        }
        HudProfiles.select(swimming);
        HudProfiles.use(boat);
        HudProfiles.initialize(directory);
        check(HudProfiles.current().id().equals(boat) && HudProfiles.defaultId().equals(fallback) && boat.equals(HudProfiles.pinnedId()));
        HudProfiles.setDefault(swimming);
        check(HudProfiles.current().id().equals(boat) && boat.equals(HudProfiles.pinnedId()));
        HudProfiles.select(null);
        check(HudProfiles.current().id().equals(swimming) && HudProfiles.pinnedId() == null);
        HudProfiles.setDefault(fallback);
        HudProfiles.setRules(List.of(disabled), 2);
        check(!HudProfiles.hasEnabledRules());
        HudProfiles.use(fallback);
        check(HudProfiles.current().id().equals(fallback) && fallback.equals(HudProfiles.pinnedId()));
        List<Rule> rules = List.of(disabled, riding, water, dimension);
        HudProfiles.setRules(rules, 2);
        HudProfiles.initialize(directory);
        check(HudProfiles.hasEnabledRules() && HudProfiles.rules().equals(rules) && HudProfiles.debounce() == 2);
        check(!HudProfiles.tick(false, Type.SURVIVAL, true, true, ""));
        check(!HudProfiles.tick(false, Type.SURVIVAL, true, true, "") && fallback.equals(HudProfiles.pinnedId()));
        HudProfiles.select(null);
        String metadata = Files.readString(directory.resolve("index.json"));
        check(!metadata.contains("\"priority\""));
        check(!HudProfiles.tick(false, Type.SURVIVAL, true, true, ""));
        check(!HudProfiles.tick(true, Type.SURVIVAL, true, true, ""));
        check(!HudProfiles.tick(false, Type.SURVIVAL, true, true, ""));
        check(HudProfiles.tick(false, Type.SURVIVAL, true, true, NETHER) && HudProfiles.current().id().equals(boat));
        check(!HudProfiles.tick(false, Type.SURVIVAL, false, false, NETHER));
        check(HudProfiles.tick(false, Type.SURVIVAL, false, false, NETHER) && HudProfiles.current().id().equals(swimming));
        check(!HudProfiles.tick(false, Type.SURVIVAL, false, false, ""));
        check(HudProfiles.tick(false, Type.SURVIVAL, false, false, "") && HudProfiles.current().id().equals(fallback));
        check(metadata.equals(Files.readString(directory.resolve("index.json"))));
        HudProfiles.setRules(List.of(water, riding), 0);
        HudProfiles.initialize(directory);
        check(HudProfiles.tick(false, Type.SURVIVAL, true, true, "") && HudProfiles.current().id().equals(swimming));
        HudProfiles.setRules(List.of(disabled), 0);
        check(HudProfiles.wouldChangeSelection(swimming) && HudProfiles.wouldChangeSelection(fallback));
        HudProfiles.use(swimming);
        check(!HudProfiles.wouldChangeSelection(swimming) && !HudProfiles.tick(false, Type.SURVIVAL, false, false, ""));
        HudProfiles.select(null);
        check(!HudProfiles.wouldChangeSelection(fallback));
        HudProfiles.setRules(List.of(water, riding), 0);
        check(HudProfiles.wouldChangeSelection(fallback));
        HudProfiles.use(boat);
        reject(() -> HudProfiles.use(null));
        check(boat.equals(HudProfiles.pinnedId()) && fallback.equals(HudProfiles.defaultId()));
        check(!HudProfiles.tick(false, Type.SURVIVAL, false, true, "") && HudProfiles.current().id().equals(boat));
        HudProfiles.delete(boat);
        check(HudProfiles.pinnedId() == null && HudProfiles.rules().equals(List.of(water)));
        reject(() -> HudProfiles.setRules(List.of(riding), 0));
    }

    private static void failures(Path directory) throws IOException {
        Path index = directory.resolve("index.json");
        String metadata = Files.readString(index);
        HudProfile original = HudProfiles.current();
        String other = HudProfiles.all().getLast().id();
        String malformed = "{\"profiles\":{}}";
        Files.writeString(index, malformed);
        reject(() -> HudProfiles.select(other));
        check(Files.readString(index).equals(malformed) && HudProfiles.pinnedId() == null && HudProfiles.current() == original);
        Files.delete(index);
        Files.createDirectory(index);
        reject(() -> HudProfiles.create("Uncommitted"));
        reject(() -> HudProfiles.select(original.id()));
        check(HudProfiles.current() == original && HudProfiles.all().size() == 2 && HudProfiles.pinnedId() == null);
        try (var files = Files.list(directory)) {
            check(files.count() == 5);
        }
        Files.delete(index);
        Files.writeString(index, metadata);
        Path snapshot = snapshot(directory, original.id());
        Files.writeString(snapshot, "{broken");
        reject(() -> HudProfiles.rename(original.id(), "Would overwrite a broken file"));
        reject(() -> HudProfiles.delete(original.id()));
        check(HudProfiles.current() == original);
        HudProfiles.initialize(directory);
        check(!HudProfiles.writable() && !HudProfiles.saveLayout(HudLayout.DEFAULT.toggleSnap()));
        check(Files.readString(snapshot).equals("{broken") && Files.readString(index).equals(metadata));
        reject(() -> HudProfiles.create("Read-only"));
    }

    private static void competingSaves(Path first, Path second) throws IOException {
        HudProfiles.initialize(first);
        HudProfile original = HudProfiles.current();
        Path initial = snapshot(first, original.id());
        HudProfiles.initialize(second);
        check(original.equals(HudProfiles.current()));
        check(!initial.getFileName().equals(snapshot(second, original.id()).getFileName()));

        HudProfileFiles competitor = new HudProfileFiles(second);
        var previous = competitor.loadIndex();
        var entry = previous.entry(original.id());
        var reassigned = previous.withProfiles(List.of(entry.withSlot(2)));
        try (FileChannel channel = FileChannel.open(second.resolve("index.lock"), StandardOpenOption.WRITE);
             var lock = channel.lock()) {
            reject(() -> HudProfiles.rename(original.id(), "Busy"));
            check(HudProfiles.current().equals(original) && competitor.loadIndex().equals(previous));
            try (var files = Files.list(second)) {
                check(files.count() == 3);
            }
        }
        HudProfiles.rename(original.id(), "Published");
        check(Files.notExists(second.resolve(entry.snapshotId() + ".json")));
        reject(() -> competitor.saveIndex(previous, reassigned));
        HudProfiles.initialize(second);
        check(HudProfiles.writable() && HudProfiles.current().name().equals("Published") && HudProfiles.slot(original.id()) == 1);
    }

    private static void reject(Runnable operation) {
        try {
            operation.run();
            throw new AssertionError("Expected HUD profile operation to be rejected");
        } catch (IllegalArgumentException | IllegalStateException expected) {
            // Expected validation or storage failure.
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("HUD profile regression");
        }
    }
}
