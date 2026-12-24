package net.zhaiji.shardui.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.network.chat.Component;
import net.zhaiji.shardui.client.event.ClientEventHandler;
import net.zhaiji.shardui.client.scale.ScaleRules;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

public final class ScaleOptions {
    private final Minecraft minecraft = Minecraft.getInstance();
    private final Sizes sizes = new Sizes(this.minecraft);
    private final CycleButton<Integer> guiSize;
    private final CycleButton<Integer> hudSize;

    public ScaleOptions(GridLayout.RowHelper rows) {
        int current = this.minecraft.options.guiScale().get();
        ScaleRules.initializeHud(current);
        this.guiSize = rows.addChild(this.sizes.button(ScaleLabels.text("gui_size"), current, value -> {
            ScaleRules.initializeHud(this.minecraft.options.guiScale().get());
            this.minecraft.options.guiScale().set(value);
            this.minecraft.options.save();
        }));
        this.hudSize = rows.addChild(this.sizes.button(ScaleLabels.text("hud_size"), ScaleRules.hudSize(), value -> {
            if (ScaleRules.setHudSize(value)) {
                ClientEventHandler.refresh(this.minecraft);
            } else {
                this.refresh();
            }
        }));
    }

    public void refresh() {
        this.sizes.update(this.minecraft);
        this.guiSize.setValue(this.sizes.clamp(this.minecraft.options.guiScale().get()));
        this.hudSize.setValue(this.sizes.clamp(ScaleRules.hudSize()));
    }

    static CycleButton<Integer> sizeButton(Minecraft minecraft, boolean hud, int current, IntConsumer onChange) {
        return new Sizes(minecraft).button(ScaleLabels.text(hud ? "global_hud_size" : "gui_size"), current, onChange);
    }

    static Component sizeLabel(int value) {
        return value == 0 ? Component.translatable("options.guiScale.auto") : Component.literal(Integer.toString(value));
    }

    private static final class Sizes implements CycleButton.ValueListSupplier<Integer> {
        private List<Integer> values = List.of();

        private Sizes(Minecraft minecraft) {
            this.update(minecraft);
        }

        private void update(Minecraft minecraft) {
            int maximum = minecraft.getWindow().calculateScale(0, minecraft.isEnforceUnicode());
            if (this.values.size() != maximum + 1) {
                this.values = IntStream.rangeClosed(0, maximum).boxed().toList();
            }
        }

        private int clamp(int value) {
            return Math.clamp(value, 0, this.values.getLast());
        }

        private CycleButton<Integer> button(Component label, int current, IntConsumer onChange) {
            return CycleButton.<Integer>builder(ScaleOptions::sizeLabel)
                    .withValues(this)
                    .withInitialValue(this.clamp(current))
                    .create(label, (button, value) -> onChange.accept(value));
        }

        @Override
        public List<Integer> getSelectedList() {
            return this.values;
        }

        @Override
        public List<Integer> getDefaultList() {
            return this.values;
        }
    }
}
