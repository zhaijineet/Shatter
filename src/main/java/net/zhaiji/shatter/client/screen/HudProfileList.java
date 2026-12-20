package net.zhaiji.shatter.client.screen;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.function.IntConsumer;

final class HudProfileList extends ObjectSelectionList<HudProfileList.Row> {
    private IntConsumer select = index -> {};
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
            Row row = this.getEntry(Math.clamp(initial, 0, this.getItemCount() - 1));
            this.setSelected(row);
            this.centerScrollOn(row);
        }
    }

    @Override
    protected void ensureVisible(Row row) {
        if (this.height < this.itemHeight * 3 + 8) {
            this.centerScrollOn(row);
        } else {
            super.ensureVisible(row);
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
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            if (hovered) {
                graphics.fill(left, top, left + width - 4, top + height, 0x32FFFFFF);
                if (hoveredRow != this) {
                    hoveredRow = this;
                    tooltipTime = Util.getMillis() + 450;
                } else if (this.tooltip != null && minecraft.screen != null && Util.getMillis() >= tooltipTime) {
                    minecraft.screen.setTooltipForNextRenderPass(this.tooltip);
                }
            }
            int right = left + width - 8;
            if (this.detail != null) {
                int start = right - Math.min(width / 2, minecraft.font.width(this.detail));
                AbstractWidget.renderScrollingString(graphics, minecraft.font, this.detail, start, top, right, top + height, 0xCCCCCC);
                right = start - 6;
            }
            AbstractWidget.renderScrollingString(graphics, minecraft.font, this.label, left + 4,
                    left + 4, top, right, top + height, 0xFFFFFF);
        }

        @Override
        public Component getNarration() {
            return this.detail == null ? this.label : this.label.copy().append(" ").append(this.detail);
        }
    }
}
