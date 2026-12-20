package net.zhaiji.shatter.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.function.IntConsumer;

final class HudProfileList extends ObjectSelectionList<HudProfileList.Row> {
    private IntConsumer select = index -> {};
    private IntConsumer toggle;

    HudProfileList(Minecraft minecraft, int width, int top, int height) {
        super(minecraft, width, height, top, 20);
    }

    @Override
    public int getRowWidth() {
        return Math.min(360, this.width - 40);
    }

    void add(Component label) {
        this.addEntry(new Row(this.getItemCount(), label));
    }

    void label(int index, Component label) {
        this.getEntry(index).label = label;
    }

    void onToggle(IntConsumer toggle) {
        this.toggle = toggle;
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
        private Component label;

        Row(int index, Component label) {
            this.index = index;
            this.label = label;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            if (hovered) {
                graphics.fill(left, top, left + width - 4, top + height, 0x32FFFFFF);
            }
            AbstractWidget.renderScrollingString(graphics, minecraft.font, this.label, left + 4,
                    left + 4, top, left + width - 8, top + height, 0xFFFFFF);
        }

        @Override
        public Component getNarration() {
            return this.label;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (toggle != null && button == 0) {
                toggle.accept(this.index);
            }
            return button == 0;
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (toggle == null || !CommonInputs.selected(keyCode)) {
                return false;
            }
            toggle.accept(this.index);
            return true;
        }
    }
}
