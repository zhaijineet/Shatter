package net.zhaiji.shardui.client.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

public final class HudSearch {
    public static final int MAX_LENGTH = 256;
    public static final List<String> FIELDS = List.of("@", "#", "name:", "id:");
    public static final List<String> STATES = List.of("#hidden", "#locked", "#group", "#modified", "#selected");

    private record Entry(String id, String namespace, String name, String modName, boolean locked, boolean hidden,
                         boolean group, boolean modified, boolean selected) {}

    public record Term(int start, int end, String prefix) {
        public String replace(String query, String suggestion) {
            String result = query.substring(0, start) + suggestion + query.substring(end);
            return result.length() <= MAX_LENGTH ? result : query;
        }
    }

    public enum Status { COMPLETE, INCOMPLETE, INVALID }

    private final List<List<Predicate<Entry>>> alternatives = new ArrayList<>();
    private Status status = Status.COMPLETE;

    private HudSearch() {}

    private static int endOfTerm(String input, int start) {
        boolean quoted = false;
        for (int index = start; index < input.length(); index++) {
            char character = input.charAt(index);
            if (character == '"') {
                quoted = !quoted;
            } else if (!quoted && (character == '|' || Character.isWhitespace(character))) {
                return index;
            }
        }
        return input.length();
    }

    public static Term termAt(String input, int cursor) {
        int start = 0;
        int end = endOfTerm(input, start);
        while (cursor > end) {
            start = end + 1;
            end = endOfTerm(input, start);
        }
        if (start < cursor && input.charAt(start) == '-') {
            start++;
        }
        return new Term(start, end, normalize(input.substring(start, cursor)));
    }

    public static HudSearch parse(String query) {
        String input = normalize(query);
        HudSearch search = new HudSearch();
        List<Predicate<Entry>> terms = new ArrayList<>();
        boolean hasToken = false;
        for (int start = 0; start <= input.length();) {
            int end = endOfTerm(input, start);
            if (end > start) {
                hasToken = true;
                String token = input.substring(start, end);
                Predicate<Entry> condition = condition(token);
                boolean openQuote = token.chars().filter(character -> character == '"').count() % 2 != 0;
                if (condition != null) {
                    terms.add(condition);
                } else if (!openQuote) {
                    String value = token.startsWith("-") ? token.substring(1) : token;
                    if (value.startsWith("#") && STATES.stream().noneMatch(state -> state.startsWith(value))) {
                        search.status = Status.INVALID;
                    } else if (value.contains("\"")) {
                        search.status = Status.INVALID;
                    }
                }
                if ((condition == null || openQuote) && search.complete()) {
                    search.status = Status.INCOMPLETE;
                }
            }
            if (end == input.length() || input.charAt(end) == '|') {
                if (!terms.isEmpty()) {
                    search.alternatives.add(terms);
                    terms = new ArrayList<>();
                }
                if (!hasToken && !input.isBlank() && search.status != Status.INVALID) {
                    search.status = end == input.length() ? Status.INCOMPLETE : Status.INVALID;
                }
                hasToken = false;
            }
            start = end + 1;
        }
        return search;
    }

    private static Predicate<Entry> condition(String token) {
        boolean excluded = token.startsWith("-");
        String value = excluded ? token.substring(1) : token;
        String field = FIELDS.stream().filter(value::startsWith).findFirst().orElse("");
        String text = value.substring(field.length()).replace("\"", "");
        if (text.isBlank()) {
            return null;
        }
        Predicate<Entry> condition = switch (field) {
            case "#" -> switch (text) {
                case "locked" -> Entry::locked;
                case "hidden" -> Entry::hidden;
                case "group" -> Entry::group;
                case "modified" -> Entry::modified;
                case "selected" -> Entry::selected;
                default -> null;
            };
            case "@" -> entry -> entry.namespace.contains(text) || entry.modName.contains(text);
            case "name:" -> entry -> entry.name.contains(text);
            case "id:" -> entry -> entry.id.contains(text);
            default -> entry -> entry.name.contains(text) || entry.id.contains(text) || entry.modName.contains(text);
        };
        return condition == null ? null : excluded ? condition.negate() : condition;
    }

    public Status status() {
        return status;
    }

    public boolean complete() {
        return status == Status.COMPLETE;
    }

    public boolean empty() {
        return complete() && alternatives.isEmpty();
    }

    public boolean matches(String id, String name, String modName, boolean locked, boolean hidden, boolean group,
                           boolean modified, boolean selected) {
        if (status == Status.INVALID || alternatives.isEmpty()) {
            return empty();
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
