package net.zhaiji.shardui.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.zhaiji.shardui.client.scale.ScaleDraft;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static net.zhaiji.shardui.client.screen.ScaleLabels.text;

final class ScaleTargetList extends ObjectSelectionList<ScaleTargetList.Target> {
    private final Consumer<String> select;
    private Target hoveredTarget;
    private long tooltipTime;

    ScaleTargetList(Minecraft minecraft, int width, int height, ScaleDraft draft, String selected, Consumer<String> select) {
        super(minecraft, width, height - 90, 56, 34);
        this.select = select;
        String active = draft.match();
        List<Target> parents = new ArrayList<>();
        List<Target> packages = new ArrayList<>();
        Target mod = null;
        for (String key : draft.targets()) {
            if (ScaleLabels.global(key)) {
                continue;
            }
            String scope = ScaleLabels.scope(draft, key);
            int level = scope.equals("parent") ? parents.size() + 1 : 0;
            Target entry = new Target(draft, key, active.equals(key), selected.equals(key), level);
            switch (scope) {
                case "parent" -> parents.add(entry);
                case "package" -> packages.add(entry);
                case "mod" -> mod = entry;
                default -> this.addEntry(entry);
            }
        }
        this.addGroup(draft, "parents", parents);
        this.addGroup(draft, "packages", packages);
        if (mod != null) {
            this.addEntry(mod);
        }
        for (Target entry : this.children()) {
            if (entry.editing) {
                this.setSelected(entry);
                this.scrollToEntry(entry);
                break;
            }
        }
    }

    private void addGroup(ScaleDraft draft, String key, List<Target> members) {
        if (members.isEmpty()) {
            return;
        }
        Target group = new Target(draft, key, members);
        this.addEntry(group);
        if (group.expanded) {
            members.forEach(this::addEntry);
        }
    }

    @Override
    public int getRowWidth() {
        return Math.min(308, this.width - 40);
    }

    private static Component packagePath(String path) {
        int start = path.lastIndexOf('.') + 1;
        return Component.empty().append(Component.literal(path.substring(0, start)).withStyle(ChatFormatting.GRAY))
                .append(path.substring(start));
    }

    final class Target extends ObjectSelectionList.Entry<Target> {
        private final String key;
        private final List<Component> titles;
        private final Component status;
        private final Component details;
        private final boolean editing;
        private final boolean active;
        private final int indent;
        private final List<Target> members;
        private boolean expanded;
        private boolean pressed;

        private Target(ScaleDraft draft, String key, boolean active, boolean editing, int level) {
            this.key = key;
            this.active = active;
            this.editing = editing;
            this.members = List.of();
            boolean packageRule = key.startsWith("package:");
            this.indent = level > 0 || packageRule ? 12 : 0;
            if (packageRule) {
                this.titles = this.packageTitles(key.substring("package:".length()));
            } else {
                Component name = level > 0 ? text("ancestor", level, RuleNames.parent(draft.targets(), key)) : ScaleLabels.name(draft, key);
                this.titles = List.of(this.title(name));
            }
            ScaleDraft.Mode mode = draft.mode(key);
            if (mode == ScaleDraft.Mode.INDEPENDENT) {
                Component value = Component.literal(ScaleLabels.percent(draft, key) + "%");
                this.status = active ? text("active", value) : value;
            } else {
                this.status = ScaleLabels.mode(draft, key, mode);
            }
            this.details = ScaleLabels.details(draft, key, minecraft.font);
        }

        private Component title(Component name) {
            return this.editing ? text("editing", name) : name;
        }

        private List<Component> packageTitles(String path) {
            int available = getRowWidth() - 12 - this.indent - minecraft.font.width(this.title(Component.empty()));
            int split = RuleNames.packageBreak(path, available, minecraft.font::width);
            if (split == 0) {
                return List.of(this.title(packagePath(path)));
            }
            return List.of(this.title(packagePath(path.substring(0, split))), packagePath(path.substring(split)));
        }

        private Target(ScaleDraft draft, String key, List<Target> members) {
            this.key = key;
            this.members = members;
            this.indent = 0;
            this.editing = false;
            Target match = members.stream().filter(member -> member.active).findFirst().orElse(null);
            this.active = match != null;
            this.expanded = this.active || members.stream().anyMatch(member -> member.editing);
            this.titles = List.of(text(key, Component.literal(Integer.toString(members.size())).withStyle(net.minecraft.ChatFormatting.GRAY)));
            this.details = text(key + ".hint");
            if (match == null) {
                this.status = this.details;
            } else {
                Component source = draft.mode(match.key) == ScaleDraft.Mode.GLOBAL
                        ? ScaleLabels.name(draft, match.key) : ScaleLabels.source(draft, match.key);
                this.status = text("active", source);
            }
        }

        private void activate() {
            if (this.members.isEmpty()) {
                select.accept(this.key);
                return;
            }
            List<Target> visible = new ArrayList<>(children());
            int start = visible.indexOf(this) + 1;
            if (this.expanded) {
                visible.subList(start, start + this.members.size()).clear();
            } else {
                visible.addAll(start, this.members);
            }
            this.expanded = !this.expanded;
            replaceEntries(visible);
            refreshScrollAmount();
            setSelected(this);
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            int left = this.getContentX();
            int top = this.getContentY();
            int height = this.getContentHeight();
            ListStyle.background(graphics, left, top, this.getContentRight(), height, !this.members.isEmpty(), hovered, false);
            if (hovered) {
                if (hoveredTarget != this) {
                    hoveredTarget = this;
                    tooltipTime = Util.getMillis() + 450;
                } else if (this.members.isEmpty() && minecraft.screen != null && Util.getMillis() >= tooltipTime) {
                    graphics.setTooltipForNextFrame(Tooltip.splitTooltip(minecraft, this.details), mouseX, mouseY);
                }
            }
            int contentLeft = left + 4 + this.indent;
            int lineHeight = this.titles.size() == 1 ? 12 : 10;
            int lineTop = top + (height - (this.titles.size() + 1) * lineHeight) / 2;
            if (!this.members.isEmpty()) {
                ListArrow.draw(graphics, contentLeft, lineTop, lineHeight, this.expanded);
                contentLeft += ListArrow.COLUMN_WIDTH;
            }
            var renderer = graphics.textRenderer();
            int contentRight = this.getContentRight() - 4;
            for (Component title : this.titles) {
                renderer.acceptScrolling(this.editing ? title.copy().withColor(0xFFFFA0) : title,
                        contentLeft, contentLeft, contentRight, lineTop, lineTop + lineHeight);
                lineTop += lineHeight;
            }
            renderer.acceptScrolling(this.status.copy().withColor(this.active ? 0x80FF80 : 0xBBBBBB),
                    contentLeft, contentLeft, contentRight, lineTop, lineTop + lineHeight);
        }

        @Override
        public Component getNarration() {
            Component action = this.members.isEmpty() ? this.details : text(this.expanded ? "collapse" : "expand");
            var title = Component.empty();
            this.titles.forEach(title::append);
            return title.append(". ").append(this.status).append(". ").append(action);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            this.pressed = event.button() == 0;
            return this.pressed;
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent event) {
            boolean activate = this.pressed && event.button() == 0 && ScaleTargetList.this.isMouseOver(event.x(), event.y())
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
