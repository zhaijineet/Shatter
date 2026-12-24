package net.zhaiji.shardui.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntConsumer;
import java.util.function.Supplier;

final class HudProfileList extends ObjectSelectionList<HudProfileList.Row> {
    private record Click(Row row, double x, double y, long time) {
        boolean matches(Row row, double x, double y) {
            return this.row == row && Math.hypot(x - this.x, y - this.y) < 4;
        }
    }

    private IntConsumer select = index -> {};
    private Supplier<Button> doubleClick = () -> null;
    private Click pressed;
    private Click lastClick;
    private Row hoveredRow;
    private long tooltipTime;

    HudProfileList(Minecraft minecraft, int width, int top, int height) {
        super(minecraft, width, height, top, 20);
    }

    @Override
    public int getRowWidth() {
        return Math.min(360, this.width - 40);
    }

    void add(Component label) {
        this.add(label, null);
    }

    void add(Component label, @Nullable Component tooltip) {
        this.add(label, tooltip, null);
    }

    void add(Component label, @Nullable Component tooltip, @Nullable Component detail) {
        this.addEntry(new Row(this.getItemCount(), label, tooltip, detail));
    }

    void clearRows() {
        this.setFocused(null);
        this.clearEntries();
        this.setScrollAmount(0);
    }

    void onSelect(int initial, IntConsumer select) {
        this.select = select;
        if (!this.children().isEmpty()) {
            Row row = this.children().get(Math.clamp(initial, 0, this.getItemCount() - 1));
            this.setSelected(row);
            this.centerScrollOn(row);
        }
    }

    void onDoubleClick(Supplier<Button> button) {
        this.doubleClick = button;
    }

    void cancelClick() {
        this.pressed = null;
        this.lastClick = null;
    }

    @Override
    public void setScrollAmount(double scroll) {
        this.cancelClick();
        super.setScrollAmount(scroll);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClicked) {
        boolean handled = super.mouseClicked(event, doubleClicked);
        Row row = handled && event.button() == 0 ? this.getEntryAtPosition(event.x(), event.y()) : null;
        Button action = row == null ? null : this.doubleClick.get();
        if (action == null || !action.isActive() || !this.minecraft.isWindowActive()) {
            this.cancelClick();
        } else {
            this.pressed = new Click(row, event.x(), event.y(), Util.getMillis());
        }
        return handled;
    }

    private boolean overPressedRow(MouseButtonEvent event) {
        return this.isMouseOver(event.x(), event.y()) && this.pressed.matches(this.getEntryAtPosition(event.x(), event.y()), event.x(), event.y());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.pressed != null && !this.overPressedRow(event)) {
            this.cancelClick();
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean handled = super.mouseReleased(event);
        if (this.pressed == null || event.button() != 0) {
            return handled;
        }
        long now = Util.getMillis();
        Row row = this.pressed.row;
        boolean valid = this.minecraft.isWindowActive() && this.getFocused() == row && this.getSelected() == row
                && this.overPressedRow(event) && now - this.pressed.time <= MouseHandler.DOUBLE_CLICK_THRESHOLD_MS;
        Click previous = this.lastClick;
        this.cancelClick();
        Button action = valid ? this.doubleClick.get() : null;
        if (action != null && action.isActive()) {
            if (previous != null && previous.matches(row, event.x(), event.y()) && now - previous.time <= MouseHandler.DOUBLE_CLICK_THRESHOLD_MS) {
                action.playDownSound(this.minecraft.getSoundManager());
                action.onPress(event);
            } else {
                this.lastClick = new Click(row, event.x(), event.y(), now);
            }
        }
        return true;
    }

    @Override
    protected void scrollToEntry(Row row) {
        if (this.height < this.defaultEntryHeight * 3 + 8) {
            this.centerScrollOn(row);
        } else {
            super.scrollToEntry(row);
        }
    }

    @Override
    public void setSelected(@Nullable Row row) {
        super.setSelected(row);
        if (row != null) {
            this.select.accept(row.index);
        }
    }

    final class Row extends ObjectSelectionList.Entry<Row> {
        private final int index;
        private final Component label;
        private final Component tooltip;
        private final Component detail;

        Row(int index, Component label, @Nullable Component tooltip, @Nullable Component detail) {
            this.index = index;
            this.label = label;
            this.tooltip = tooltip;
            this.detail = detail;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            int left = this.getContentX();
            int top = this.getContentY();
            int height = this.getContentHeight();
            if (hovered) {
                graphics.fill(left, top, this.getContentRight(), top + height, 0x32FFFFFF);
                if (hoveredRow != this) {
                    hoveredRow = this;
                    tooltipTime = Util.getMillis() + 450;
                } else if (this.tooltip != null && minecraft.screen != null && Util.getMillis() >= tooltipTime) {
                    graphics.setTooltipForNextFrame(Tooltip.splitTooltip(minecraft, this.tooltip), mouseX, mouseY);
                }
            }
            var renderer = graphics.textRenderer();
            int right = this.getContentRight() - 4;
            if (this.detail != null) {
                int start = right - Math.min(this.getWidth() / 2, minecraft.font.width(this.detail));
                renderer.acceptScrollingWithDefaultCenter(this.detail.copy().withColor(0xCCCCCC), start, right, top, top + height);
                right = start - 6;
            }
            renderer.acceptScrolling(this.label, left + 4, left + 4, right, top, top + height);
        }

        @Override
        public Component getNarration() {
            return this.detail == null ? this.label : this.label.copy().append(" ").append(this.detail);
        }
    }
}
