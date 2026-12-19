package net.zhaiji.shatter.client.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

public final class HudSearch {
    private record Entry(String id, String namespace, String name, String modName, boolean locked, boolean hidden,
                         boolean group, boolean modified, boolean selected) {}

    private final List<List<Predicate<Entry>>> alternatives;

    private HudSearch(List<List<Predicate<Entry>>> alternatives) {
        this.alternatives = alternatives;
    }

    public static HudSearch parse(String query) {
        String input = normalize(query);
        List<List<Predicate<Entry>>> alternatives = new ArrayList<>();
        List<Predicate<Entry>> terms = new ArrayList<>();
        boolean quoted = false;
        int start = 0;
        for (int index = 0; index <= input.length(); index++) {
            boolean end = index == input.length();
            char character = end ? '|' : input.charAt(index);
            if (character == '"') {
                quoted = !quoted;
            }
            if (!end && (quoted || character != '|' && !Character.isWhitespace(character))) {
                continue;
            }
            if (index > start) {
                addTerm(terms, input.substring(start, index));
            }
            if (character == '|' && !terms.isEmpty()) {
                alternatives.add(terms);
                terms = new ArrayList<>();
            }
            start = index + 1;
        }
        return new HudSearch(alternatives);
    }

    private static void addTerm(List<Predicate<Entry>> terms, String token) {
        boolean excluded = token.startsWith("-");
        String value = excluded ? token.substring(1) : token;
        boolean mod = value.startsWith("@");
        boolean status = value.startsWith("#");
        String text = value.substring(mod || status ? 1 : 0).replace("\"", "");
        if (text.isBlank()) {
            return;
        }
        Predicate<Entry> condition;
        if (status) {
            condition = switch (text) {
                case "locked", "锁定" -> Entry::locked;
                case "hidden", "隐藏" -> Entry::hidden;
                case "group", "组合" -> Entry::group;
                case "modified", "已修改" -> Entry::modified;
                case "selected", "已选" -> Entry::selected;
                default -> null;
            };
            if (condition == null) {
                terms.add(entry -> false);
                return;
            }
        } else if (mod) {
            condition = entry -> entry.namespace.contains(text) || entry.modName.contains(text);
        } else {
            condition = entry -> entry.name.contains(text) || entry.id.contains(text) || entry.modName.contains(text);
        }
        terms.add(excluded ? condition.negate() : condition);
    }

    public boolean empty() {
        return alternatives.isEmpty();
    }

    public boolean matches(String id, String name, String modName, boolean locked, boolean hidden, boolean group,
                           boolean modified, boolean selected) {
        if (empty()) {
            return true;
        }
        String identifier = normalize(id);
        int separator = identifier.indexOf(':');
        String namespace = separator < 0 ? identifier : identifier.substring(0, separator);
        Entry entry = new Entry(identifier, namespace, normalize(name), normalize(modName), locked, hidden, group, modified, selected);
        for (List<Predicate<Entry>> terms : alternatives) {
            if (terms.stream().allMatch(condition -> condition.test(entry))) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT);
    }
}
