package net.zhaiji.shardui.client.hud;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.zhaiji.shardui.client.hud.HudConditions.Rule;
import net.zhaiji.shardui.client.hud.HudProfiles.Effect;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class HudProfileFiles {
    private static final int MAX_BYTES = 1 << 20;
    private static final Gson JSON = new Gson();
    private final Path directory;
    private final Path index;
    private final Path share;

    HudProfileFiles(Path directory) {
        this.directory = directory;
        index = directory.resolve("index.json");
        share = directory.resolve("share.json");
    }

    record Entry(String id, String snapshotId, double multiplier, int slot) {
        Entry {
            HudProfile.checkId(id);
            HudProfile.checkId(snapshotId);
            HudProfile.checkMultiplier(multiplier);
            if (slot < -1 || slot >= HudProfiles.SLOT_COUNT) {
                throw new IllegalArgumentException("Invalid HUD profile slot");
            }
        }

        Entry withSlot(int slot) {
            return new Entry(id, snapshotId, multiplier, slot);
        }
    }

    private record LegacyIndex(int version, List<Entry> profiles, String defaultId, String pinnedId, List<Rule> rules, int debounce) {
        Index migrate() {
            boolean automatic = pinnedId == null && rules.stream().anyMatch(Rule::enabled);
            String selected = !automatic && pinnedId == null ? defaultId : pinnedId;
            return new Index(2, profiles, defaultId, selected, rules, debounce, automatic, Effect.NONE, HudProfiles.DEFAULT_DURATION_MILLIS);
        }
    }

    record Index(int version, List<Entry> profiles, String defaultId, String pinnedId, List<Rule> rules, int debounce,
                 boolean automatic, Effect effect, int durationMillis) {
        Index {
            profiles = List.copyOf(profiles);
            rules = List.copyOf(rules);
            if (version != 2 || profiles.isEmpty() || profiles.size() > HudProfiles.MAX_PROFILES
                    || rules.size() > HudProfiles.MAX_RULES || debounce < 0 || debounce > 200
                    || automatic != (pinnedId == null) || effect == null
                    || durationMillis < HudProfiles.MIN_DURATION_MILLIS || durationMillis > HudProfiles.MAX_DURATION_MILLIS
                    || durationMillis % HudProfiles.DURATION_STEP_MILLIS != 0) {
                throw new IllegalArgumentException("Invalid HUD profile index");
            }
            Set<String> ids = new HashSet<>();
            Set<String> snapshots = new HashSet<>();
            Set<Integer> slots = new HashSet<>();
            for (Entry entry : profiles) {
                if (!ids.add(entry.id()) || !snapshots.add(entry.snapshotId()) || entry.slot() != -1 && !slots.add(entry.slot())) {
                    throw new IllegalArgumentException("Duplicate HUD profile, snapshot or slot");
                }
            }
            if (!ids.contains(defaultId) || pinnedId != null && !ids.contains(pinnedId)
                    || rules.stream().anyMatch(rule -> !ids.contains(rule.profileId()))) {
                throw new IllegalArgumentException("Invalid HUD profile reference");
            }
        }

        Index withProfiles(List<Entry> profiles) {
            return new Index(version, profiles, defaultId, pinnedId, rules, debounce, automatic, effect, durationMillis);
        }

        Index withSelection(boolean automatic, String id) {
            return new Index(version, profiles, defaultId, automatic ? null : id, rules, debounce, automatic, effect, durationMillis);
        }

        Index withEffect(Effect effect, int durationMillis) {
            return new Index(version, profiles, defaultId, pinnedId, rules, debounce, automatic, effect, durationMillis);
        }

        Index withRules(List<Rule> rules, int debounce) {
            return new Index(version, profiles, defaultId, pinnedId, rules, debounce, automatic, effect, durationMillis);
        }

        Index withDefault(String id) {
            return new Index(version, profiles, id, pinnedId, rules, debounce, automatic, effect, durationMillis);
        }

        Entry entry(String id) {
            return profiles.stream().filter(entry -> entry.id().equals(id)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Unknown HUD profile"));
        }
    }

    Index loadIndex() throws IOException {
        Files.createDirectories(directory);
        if (Files.notExists(index, LinkOption.NOFOLLOW_LINKS)) {
            try (var files = Files.newDirectoryStream(directory, "*.json")) {
                for (Path file : files) {
                    if (!file.equals(share)) {
                        throw new IOException("HUD profile index missing in " + directory);
                    }
                }
            }
            return null;
        }
        try {
            JsonObject object = parse(read(index));
            if (object.get("version") instanceof JsonPrimitive version && version.getAsString().equals("1")) {
                return readFields(object, LegacyIndex.class).migrate();
            }
            return readFields(object, Index.class);
        } catch (RuntimeException failure) {
            throw new IOException("Invalid HUD profile index: " + index, failure);
        }
    }

    private static <T> T readFields(JsonObject object, Class<T> type) {
        T loaded = JSON.fromJson(object, type);
        if (!JSON.toJsonTree(loaded).equals(object)) {
            throw new IllegalArgumentException("Invalid HUD profile index fields");
        }
        return loaded;
    }

    HudProfile load(Entry entry) throws IOException {
        Shared snapshot = decode(read(path(entry.snapshotId())));
        if (snapshot.multiplier() != null) {
            throw new IllegalArgumentException("Local HUD multiplier belongs in the index");
        }
        return new HudProfile(entry.id(), snapshot.name(), snapshot.layout(), entry.multiplier());
    }

    void saveIndex(Index previous, Index updated) {
        boolean published = false;
        // 索引会被原子替换，锁必须留在独立且不删除的文件上。
        try (FileChannel channel = FileChannel.open(directory.resolve("index.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
             var lock = channel.tryLock()) {
            if (lock == null) {
                throw new IllegalStateException("HUD profile index is busy");
            }
            if (previous == null ? !Files.notExists(index, LinkOption.NOFOLLOW_LINKS) : !previous.equals(loadIndex())) {
                throw new IllegalStateException("HUD profile index changed on disk");
            }
            write(index, JSON.toJson(updated));
            published = true;
        } catch (IOException failure) {
            if (!published) {
                throw new IllegalStateException("Cannot update HUD profile index", failure);
            }
            // 已发布后解锁失败不能触发调用方删除新快照。
            System.getLogger(HudProfileFiles.class.getName()).log(System.Logger.Level.WARNING,
                    "Could not release HUD profile index lock", failure);
        }
    }

    void verify(Entry entry, HudProfile profile) {
        try {
            if (!profile.equals(load(entry))) {
                throw new IllegalStateException("HUD profile changed on disk");
            }
        } catch (IOException | RuntimeException failure) {
            throw new IllegalStateException("Cannot verify HUD profile", failure);
        }
    }

    void save(String snapshotId, HudProfile profile) {
        Path snapshot = path(snapshotId);
        if (!Files.notExists(snapshot, LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalStateException("HUD snapshot already exists");
        }
        write(snapshot, encode(profile.name(), profile.layout(), null));
    }

    void discard(String id) {
        discard(path(id));
    }

    private static void discard(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException | SecurityException failure) {
            System.getLogger(HudProfileFiles.class.getName()).log(System.Logger.Level.WARNING,
                    "Could not remove unused HUD profile file " + file, failure);
        }
    }

    String importFile() {
        try {
            return read(share);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read HUD share file", failure);
        }
    }

    boolean exportFile(String json, boolean overwrite) {
        if (overwrite) {
            write(share, json);
            return true;
        }
        try {
            if (Files.exists(share, LinkOption.NOFOLLOW_LINKS)) {
                return false;
            }
            Path temporary = stage(share, json);
            try {
                // ATOMIC_MOVE可能替换竞态中出现的文件；硬链接只在目标不存在时发布完整内容。
                Files.createLink(share, temporary);
                return true;
            } catch (IOException | UnsupportedOperationException failure) {
                // 文件已出现或文件系统不支持硬链接时，沿用原来的确认流程。
                return false;
            } finally {
                discard(temporary);
            }
        } catch (IOException | UnsupportedOperationException | SecurityException failure) {
            throw new IllegalStateException("Cannot create HUD share file", failure);
        }
    }

    private Path path(String id) {
        HudProfile.checkId(id);
        return directory.resolve(id + ".json");
    }

    record Shared(String name, HudLayout layout, Double multiplier) {}

    static String encode(String name, HudLayout layout, Double multiplier) {
        JsonObject object = new JsonObject();
        object.addProperty("version", 1);
        object.addProperty("name", name);
        object.add("layout", HudLayoutJson.write(layout));
        if (multiplier != null) {
            object.addProperty("multiplier", multiplier);
        }
        String json = object.toString();
        checkSize(json);
        return json;
    }

    static Shared decode(String json) {
        JsonObject object = parse(json);
        if (!(object.get("version") instanceof JsonPrimitive version) || !version.isNumber() || !version.getAsString().equals("1")
                || !(object.get("name") instanceof JsonPrimitive name) || !name.isString()
                || !(object.get("layout") instanceof JsonObject layout)
                || object.size() != (object.has("multiplier") ? 4 : 3)) {
            throw new IllegalArgumentException("Invalid HUD profile fields");
        }
        Double multiplier = null;
        if (object.has("multiplier")) {
            if (!(object.get("multiplier") instanceof JsonPrimitive number) || !number.isNumber()) {
                throw new IllegalArgumentException("Invalid HUD profile multiplier");
            }
            multiplier = number.getAsDouble();
            HudProfile.checkMultiplier(multiplier);
        }
        return new Shared(HudProfile.checkedName(name.getAsString()), HudLayoutJson.read(layout), multiplier);
    }

    private static String read(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Expected a HUD profile file: " + path);
        }
        try (var input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw new IOException("HUD profile too large: " + path);
            }
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        }
    }

    private static Path stage(Path path, String json) throws IOException {
        checkSize(json);
        Path temporary = Files.createTempFile(path.getParent(), ".hud-", ".tmp");
        try {
            return Files.writeString(temporary, json);
        } catch (IOException | RuntimeException failure) {
            discard(temporary);
            throw failure;
        }
    }

    private static void write(Path path, String json) {
        try {
            Path temporary = stage(path, json);
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException | RuntimeException failure) {
                discard(temporary);
                throw failure;
            }
        } catch (IOException | UnsupportedOperationException | SecurityException failure) {
            throw new IllegalStateException("Cannot save HUD profile: " + path, failure);
        }
    }

    private static void checkSize(String json) {
        if (json == null || json.length() > MAX_BYTES || json.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new IllegalArgumentException("Invalid HUD profile size");
        }
    }

    private static JsonObject parse(String json) {
        checkSize(json);
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            if (readValue(reader, 0) instanceof JsonObject object && reader.peek() == JsonToken.END_DOCUMENT) {
                return object;
            }
            throw new IllegalArgumentException("Expected one JSON object");
        } catch (IOException failure) {
            throw new IllegalArgumentException("Invalid HUD JSON", failure);
        }
    }

    // JsonParser默认允许重复字段和宽松语法，不能在校验前悄悄丢弃同名字段。
    private static JsonElement readValue(JsonReader reader, int depth) throws IOException {
        if (depth > 16) {
            throw new IllegalArgumentException("HUD JSON too deep");
        }
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                reader.beginObject();
                JsonObject object = new JsonObject();
                while (reader.hasNext()) {
                    String name = reader.nextName();
                    if (object.size() >= 32 || object.has(name)) {
                        throw new IllegalArgumentException("Too many or duplicate HUD JSON fields");
                    }
                    object.add(name, readValue(reader, depth + 1));
                }
                reader.endObject();
                yield object;
            }
            case BEGIN_ARRAY -> {
                reader.beginArray();
                JsonArray array = new JsonArray();
                while (reader.hasNext()) {
                    if (array.size() >= 4096) {
                        throw new IllegalArgumentException("Too many HUD JSON entries");
                    }
                    array.add(readValue(reader, depth + 1));
                }
                reader.endArray();
                yield array;
            }
            case NUMBER -> {
                String value = reader.nextString();
                if (value.length() > 64 || !Double.isFinite(Double.parseDouble(value))) {
                    throw new IllegalArgumentException("Invalid HUD number");
                }
                yield new JsonPrimitive(new BigDecimal(value));
            }
            case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
            case STRING -> new JsonPrimitive(reader.nextString());
            default -> throw new IllegalArgumentException("Unexpected HUD JSON token");
        };
    }
}
