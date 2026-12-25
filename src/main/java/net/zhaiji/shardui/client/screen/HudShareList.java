package net.zhaiji.shardui.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.zhaiji.shardui.client.hud.HudLayout;
import net.zhaiji.shardui.client.hud.HudLayoutJson;
import net.zhaiji.shardui.client.hud.HudRule;
import net.zhaiji.shardui.client.hud.HudSearch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static net.zhaiji.shardui.client.screen.HudProfilesScreen.text;

final class HudShareList extends ObjectSelectionList<HudShareList.Row> {
    private final Map<String, List<Row>> sections = new LinkedHashMap<>();
    private final List<String> matches = new ArrayList<>();
    private final BrowseState state;
    private Set<String> checked;
    private Runnable changed;
    private Row hoveredRow;
    private long tooltipTime;

    static final class BrowseState {
        private final Set<String> collapsed = new HashSet<>();
        private HudSearch search = HudSearch.parse("");
        private double beforeSearch;
    }

    HudShareList(Minecraft minecraft, int width, int top, int height, BrowseState state) {
        super(minecraft, width, height, top, 20);
        this.state = state;
    }

    void populate(HudLayout layout, List<String> ids, Set<String> checked, Runnable changed) {
        this.checked = checked;
        this.changed = changed;
        Set<String> explicit = HudLayoutJson.explicitIds(layout);
        for (String id : ids) {
            String namespace = id.substring(0, id.indexOf(':'));
            HudRule rule = layout.rule(id);
            Component label = HudPanel.name(id, "");
            boolean grouped = rule.link() == HudRule.Link.GROUP;
            if (grouped) {
                label = label.copy().append(" · ").append(HudPanel.name(rule.parent(), layout.groupName(rule.parent())));
            }
            Element element = new Element(id, HudPanelList.mod(id), layout.locked(id), layout.hidden(id), grouped, explicit.contains(id));
            this.sections.computeIfAbsent(namespace, key -> new ArrayList<>()).add(new Row(label, element, List.of()));
        }
    }

    List<String> namespaces() {
        return List.copyOf(this.sections.keySet());
    }

    void filter(String query) {
        HudSearch previous = this.state.search;
        HudSearch next = HudSearch.parse(query);
        double scroll = this.scrollAmount();
        if (!next.empty()) {
            if (previous.empty()) {
                this.state.beforeSearch = scroll;
            }
            scroll = 0;
        } else if (next.empty() && !previous.empty()) {
            scroll = this.state.beforeSearch;
        }
        this.state.search = next;
        this.refresh();
        this.setScrollAmount(scroll);
    }

    private void refresh() {
        this.setFocused(null);
        this.clearEntries();
        this.matches.clear();
        for (List<Row> section : this.sections.values()) {
            List<Row> members = section.stream().filter(Row::matches).toList();
            if (!members.isEmpty()) {
                String mod = members.getFirst().element.mod();
                Row heading = new Row(ListStyle.counted(Component.literal(mod), members.size(), section.size()), null, members);
                heading.expanded = !this.state.search.empty() || !this.state.collapsed.contains(heading.namespace());
                this.addEntry(heading);
                if (heading.expanded) {
                    members.forEach(this::addEntry);
                }
                members.forEach(member -> this.matches.add(member.element.id()));
            }
        }
        if (this.matches.isEmpty()) {
            this.addEntry(new Row(text(this.sections.isEmpty() ? "export.empty" : "export.no_results"), null, List.of()));
        }
        this.changed.run();
    }

    boolean canSelectMatches(boolean select) {
        return this.matches.stream().anyMatch(id -> this.checked.contains(id) != select);
    }

    void selectMatches(boolean select) {
        if (!canSelectMatches(select)) {
            return;
        }
        if (select) {
            this.checked.addAll(this.matches);
        } else {
            this.checked.removeAll(this.matches);
        }
        if (!this.state.search.empty()) {
            this.refresh();
        } else {
            this.changed.run();
        }
    }

    @Override
    public int getRowWidth() {
        return Math.min(360, this.width - 40);
    }

    @Override
    protected boolean entriesCanBeSelected() {
        return this.isFocused();
    }

    @Override
    protected void scrollToEntry(Row row) {
        if (this.height < this.defaultEntryHeight * 3 + 8) {
            this.centerScrollOn(row);
        } else {
            super.scrollToEntry(row);
        }
    }

    private record Element(String id, String mod, boolean locked, boolean hidden, boolean grouped, boolean modified) {}

    final class Row extends ObjectSelectionList.Entry<Row> {
        private final Component label;
        private final Element element;
        private final List<Row> members;
        private boolean expanded = true;
        private boolean pressed;

        Row(Component label, Element element, List<Row> members) {
            this.label = label;
            this.element = element;
            this.members = members;
        }

        private boolean matches() {
            return state.search.matches(this.element.id(), this.label.getString(), this.element.mod(), this.element.locked(),
                    this.element.hidden(), this.element.grouped(), this.element.modified(), checked.contains(this.element.id()));
        }

        private String namespace() {
            return HudPanelList.namespace(this.members.getFirst().element.id());
        }

        private void activate() {
            if (!this.members.isEmpty()) {
                List<Row> visible = new ArrayList<>(children());
                int start = visible.indexOf(this) + 1;
                if (this.expanded) {
                    visible.subList(start, start + this.members.size()).clear();
                } else {
                    visible.addAll(start, this.members);
                }
                this.expanded = !this.expanded;
                if (state.search.empty()) {
                    if (this.expanded) {
                        state.collapsed.remove(namespace());
                    } else {
                        state.collapsed.add(namespace());
                    }
                }
                replaceEntries(visible);
                refreshScrollAmount();
                setSelected(this);
            } else if (this.element != null) {
                if (!checked.remove(this.element.id())) {
                    checked.add(this.element.id());
                }
                if (!this.matches()) {
                    int index = children().indexOf(this);
                    refresh();
                    if (!children().isEmpty()) {
                        HudShareList.this.setFocused(children().get(Math.min(index, getItemCount() - 1)));
                    }
                } else {
                    changed.run();
                }
            }
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            int left = this.getContentX();
            int top = this.getContentY();
            int height = this.getContentHeight();
            ListStyle.background(graphics, left, top, this.getContentRight(), height, !this.members.isEmpty(),
                    hovered, this.element != null && checked.contains(this.element.id()));
            if (!this.members.isEmpty()) {
                ListArrow.draw(graphics, left + 4, top, height, this.expanded);
            }
            int start = left + 4 + ListArrow.COLUMN_WIDTH + (this.element == null ? 0 : ListArrow.COLUMN_WIDTH);
            graphics.textRenderer().acceptScrolling(this.label, start, start, this.getContentRight() - 4, top, top + height);
            if (hovered && this.element != null) {
                if (hoveredRow != this) {
                    hoveredRow = this;
                    tooltipTime = Util.getMillis() + 450;
                } else if (minecraft.screen != null && Util.getMillis() >= tooltipTime) {
                    graphics.setTooltipForNextFrame(Tooltip.splitTooltip(minecraft, Component.literal(this.element.id())), mouseX, mouseY);
                }
            }
        }

        @Override
        public Component getNarration() {
            if (this.element != null) {
                return CommonComponents.joinForNarration(text(checked.contains(this.element.id()) ? "export.selected" : "export.skip", this.label),
                        Component.literal(this.element.id()));
            }
            return this.members.isEmpty() ? this.label : CommonComponents.joinForNarration(this.label,
                    Component.translatable(this.expanded ? "shardui.scale.collapse" : "shardui.scale.expand"));
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            this.pressed = event.button() == 0;
            return this.pressed;
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent event) {
            boolean activate = this.pressed && event.button() == 0 && HudShareList.this.isMouseOver(event.x(), event.y())
                    && this.isMouseOver(event.x(), event.y());
            this.pressed = false;
            if (activate) {
                this.activate();
            }
            return activate;
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (event.isSelection()) {
                this.activate();
                return true;
            }
            if (!this.members.isEmpty() && (event.isLeft() || event.isRight())) {
                if (this.expanded != event.isRight()) {
                    this.activate();
                }
                return true;
            }
            return false;
        }
    }
}
