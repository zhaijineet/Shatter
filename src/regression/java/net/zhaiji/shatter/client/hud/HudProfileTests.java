package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudConditions.Rule;
import net.zhaiji.shatter.client.hud.HudConditions.Type;
import net.zhaiji.shatter.client.hud.HudProfiles.Mode;
import net.zhaiji.shatter.client.hud.HudProfiles.Preview;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
                groupSelection();
                sharing(directory);
                conditions(directory);
                failures(directory);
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

    private static void persistence(Path directory) {
        String original = HudProfiles.current().id();
        check(HudProfiles.writable() && original.equals(HudProfiles.defaultId()) && HudProfiles.pinnedId() == null);
        reject(() -> HudProfiles.delete(original));
        reject(() -> HudProfiles.create(" \t "));
        reject(() -> HudProfiles.create("组".repeat(33)));
        reject(() -> HudProfiles.setMultiplier(original, Double.NaN));
        reject(() -> HudProfiles.select("../other"));
        HudLayout layout = HudLayout.DEFAULT.toggleSnap().toggleHidden(List.of(HEALTH, OPTIONAL));
        check(HudProfiles.saveCurrent(layout, 1.5));
        HudProfile copy = HudProfiles.copy(original, "副本");
        check(copy.layout().equals(layout) && copy.multiplier() == 1.5 && !copy.id().equals(original));
        HudProfiles.rename(copy.id(), "  ../副本  ");
        HudProfiles.setDefault(copy.id());
        check(HudProfiles.current().name().equals("../副本") && Files.isRegularFile(directory.resolve(copy.id() + ".json")));
        HudProfiles.select(original);
        HudProfiles.initialize(directory);
        check(HudProfiles.current().id().equals(original) && original.equals(HudProfiles.pinnedId()));
        check(HudProfiles.defaultId().equals(copy.id()) && HudProfiles.current().layout().equals(layout));
        HudProfiles.select(null);
        check(HudProfiles.current().id().equals(copy.id()));
        HudProfiles.delete(copy.id());
        check(HudProfiles.defaultId().equals(original) && HudProfiles.current().id().equals(original));
        check(Files.notExists(directory.resolve(copy.id() + ".json")));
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
        check(json.equals(Files.readString(directory.resolve(source.id() + ".json"))));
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
        Rule riding = new Rule(boat, Type.RIDING, "", 5, true);
        Rule water = new Rule(swimming, Type.WATER, "", 5, true);
        Rule dimension = new Rule(swimming, Type.DIMENSION, NETHER, 6, true);
        Rule disabled = new Rule(fallback, Type.SURVIVAL, "", 999, false);
        reject(() -> new Rule(boat, Type.DIMENSION, "UpperCase", 1, true));
        reject(() -> HudProfiles.setRules(Collections.nCopies(129, water), 5));
        reject(() -> HudProfiles.setRules(List.of(riding), -1));
        for (Type mode : List.of(Type.SURVIVAL, Type.CREATIVE, Type.ADVENTURE, Type.SPECTATOR)) {
            Rule rule = new Rule(boat, mode, "", -1, true);
            check(HudConditions.choose(List.of(rule), fallback, mode, false, false, "").equals(boat));
        }
        List<Rule> rules = List.of(riding, water, dimension, disabled);
        HudProfiles.setRules(rules, 2);
        HudProfiles.initialize(directory);
        check(HudProfiles.rules().equals(rules) && HudProfiles.debounce() == 2);
        String metadata = Files.readString(directory.resolve("index.json"));
        check(!HudProfiles.tick(false, Type.SURVIVAL, true, true, ""));
        check(!HudProfiles.tick(true, Type.SURVIVAL, true, true, ""));
        check(!HudProfiles.tick(false, Type.SURVIVAL, true, true, ""));
        check(HudProfiles.tick(false, Type.SURVIVAL, true, true, "") && HudProfiles.current().id().equals(boat));
        check(!HudProfiles.tick(false, Type.SURVIVAL, true, true, NETHER));
        check(HudProfiles.tick(false, Type.SURVIVAL, true, true, NETHER) && HudProfiles.current().id().equals(swimming));
        check(!HudProfiles.tick(false, Type.SURVIVAL, false, false, ""));
        check(HudProfiles.tick(false, Type.SURVIVAL, false, false, "") && HudProfiles.current().id().equals(fallback));
        check(metadata.equals(Files.readString(directory.resolve("index.json"))));
        HudProfiles.setRules(List.of(water, riding), 0);
        check(HudProfiles.tick(false, Type.SURVIVAL, true, true, "") && HudProfiles.current().id().equals(swimming));
        HudProfiles.select(boat);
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
            check(files.count() == 4);
        }
        Files.delete(index);
        Files.writeString(index, metadata);
        Path snapshot = directory.resolve(original.id() + ".json");
        Files.writeString(snapshot, "{broken");
        reject(() -> HudProfiles.rename(original.id(), "Would overwrite a broken file"));
        reject(() -> HudProfiles.delete(original.id()));
        check(HudProfiles.current() == original);
        HudProfiles.initialize(directory);
        check(!HudProfiles.writable() && !HudProfiles.saveLayout(HudLayout.DEFAULT.toggleSnap()));
        check(Files.readString(snapshot).equals("{broken") && Files.readString(index).equals(metadata));
        reject(() -> HudProfiles.create("Read-only"));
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
