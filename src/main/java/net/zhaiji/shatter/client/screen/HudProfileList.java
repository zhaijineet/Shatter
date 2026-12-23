package net.zhaiji.shatter.client.screen;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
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
            Row row = this.getEntry(Math.clamp(initial, 0, this.getItemCount() - 1));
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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        Row row = handled && button == 0 ? this.getEntryAtPosition(mouseX, mouseY) : null;
        Button action = row == null ? null : this.doubleClick.get();
        if (action == null || !action.isActive() || !this.minecraft.isWindowActive()) {
            this.cancelClick();
        } else {
            this.pressed = new Click(row, mouseX, mouseY, Util.getMillis());
        }
        return handled;
    }

    private boolean overPressedRow(double mouseX, double mouseY) {
        return this.isMouseOver(mouseX, mouseY) && this.pressed.matches(this.getEntryAtPosition(mouseX, mouseY), mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.pressed != null && !this.overPressedRow(mouseX, mouseY)) {
            this.cancelClick();
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.pressed == null || button != 0) {
            return super.mouseReleased(mouseX, mouseY, button);
        }
        long now = Util.getMillis();
        Row row = this.pressed.row;
        boolean valid = this.minecraft.isWindowActive() && this.getFocused() == row && this.getSelected() == row
                && this.overPressedRow(mouseX, mouseY) && now - this.pressed.time <= DOUBLE_CLICK_THRESHOLD_MS;
        Click previous = this.lastClick;
        this.cancelClick();
        Button action = valid ? this.doubleClick.get() : null;
        if (action != null && action.isActive()) {
            if (previous != null && previous.matches(row, mouseX, mouseY) && now - previous.time <= DOUBLE_CLICK_THRESHOLD_MS) {
                action.playDownSound(this.minecraft.getSoundManager());
                action.onPress();
            } else {
                this.lastClick = new Click(row, mouseX, mouseY, now);
            }
        }
        return true;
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
