package net.zhaiji.shardui.client.hud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

public final class HudTree {
    public enum Kind { ELEMENT, CONTAINER, MISSING }

    public record Row(String id, Kind kind, int depth, boolean branch) {
        public String key() {
            return kind == Kind.CONTAINER ? "#" + id : id;
        }
    }

    private record Node(String id, Kind kind, List<Node> children) {
        Node(String id, Kind kind) {
            this(id, kind, new ArrayList<>());
        }

        void append(List<Row> rows, int depth, Set<String> collapsed) {
            Row row = new Row(id, kind, depth, !children.isEmpty());
            rows.add(row);
            if (!collapsed.contains(row.key())) {
                children.forEach(child -> child.append(rows, depth + 1, collapsed));
            }
        }
    }

    private final HudLayout layout;
    private final Function<String, String> container;
    private final Predicate<String> available;
    private final Map<String, Node> nodes = new HashMap<>();
    private final List<Node> roots = new ArrayList<>();

    private HudTree(HudLayout layout, Function<String, String> container, Predicate<String> available) {
        this.layout = layout;
        this.container = container;
        this.available = available;
    }

    public static void restoreSelection(Set<String> checked, HudLayout previous, HudLayout current,
                                        boolean editingGroup, Predicate<String> editable) {
        List<String> selected = List.copyOf(checked);
        checked.clear();
        for (String id : selected) {
            List<String> members = previous.members(id);
            List<String> candidates = members.isEmpty() || members.equals(current.members(id)) ? List.of(id) : members;
            for (String candidate : candidates) {
                HudRule rule = current.rule(candidate);
                String target = !editingGroup && rule.link() == HudRule.Link.GROUP ? rule.parent() : candidate;
                if (editable.test(target)) {
                    checked.add(target);
                }
            }
        }
    }

    public static List<Row> rows(HudLayout layout, List<String> ids, Function<String, String> container,
                                 Predicate<String> available, Predicate<String> matches, Set<String> collapsed) {
        HudTree tree = new HudTree(layout, container, available);
        for (String id : ids) {
            if (matches.test(id)) {
                tree.include(id);
            }
            for (String member : layout.members(id)) {
                if (available.test(member) && matches.test(member)) {
                    tree.include(member);
                }
            }
        }
        List<Row> rows = new ArrayList<>();
        tree.roots.forEach(root -> root.append(rows, 0, collapsed));
        return rows;
    }

    private Node include(String id) {
        Node existing = nodes.get(id);
        if (existing != null) {
            return existing;
        }
        boolean missing = !available.test(id) && !layout.followers(id).isEmpty();
        Node node = new Node(id, missing ? Kind.MISSING : Kind.ELEMENT);
        nodes.put(id, node);
        String parent = layout.rule(id).parent();
        if (missing) {
            roots.add(node);
        } else if (!parent.isEmpty()) {
            include(parent).children.add(node);
        } else {
            String category = container.apply(id);
            if (category == null) {
                roots.add(node);
            } else {
                // 容器仅用于分类，不能让指向原图层的失效绑定成为容器成员。
                nodes.computeIfAbsent("#" + category, ignored -> {
                    Node header = new Node(category, Kind.CONTAINER);
                    roots.add(header);
                    return header;
                }).children.add(node);
            }
        }
        return node;
    }
}
