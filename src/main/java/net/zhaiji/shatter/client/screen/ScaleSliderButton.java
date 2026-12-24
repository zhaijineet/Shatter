package net.zhaiji.shatter.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.client.key.HudModifiers;

import java.time.Duration;
import java.util.function.IntConsumer;

final class ScaleSliderButton extends AbstractSliderButton {
    private static final int MINIMUM = 25;
    private static final int MAXIMUM = 400;
    private final HudModifiers adjustments;
    private final IntConsumer onChange;
    private Component name;

    ScaleSliderButton(int left, int top, int width, int percent, HudModifiers adjustments, IntConsumer onChange) {
        super(left, top, width, 20, Component.empty(), 0.0);
        this.adjustments = adjustments;
        this.onChange = onChange;
        this.setPercent(percent);
        this.setTooltip(Tooltip.create(ScaleLabels.text("input_hint")));
        this.setTooltipDelay(Duration.ofMillis(450));
    }

    void label(Component name) {
        this.name = name;
        this.updateMessage();
    }

    EditBox input() {
        EditBox input = new EditBox(Minecraft.getInstance().font, this.getX(), this.getY(), this.width, this.height, this.getMessage());
        input.setMaxLength(9);
        input.setFilter(value -> value.chars().allMatch(Character::isDigit));
        input.setValue(Integer.toString(this.percent()));
        input.setHighlightPos(0);
        return input;
    }

    int inputPercent(EditBox input) {
        String value = input.getValue();
        return value.isEmpty() ? this.percent() : Math.clamp(Integer.parseInt(value), MINIMUM, MAXIMUM);
    }

    void startEditing() {
        this.canChangeValue = true;
    }

    void cancelDrag() {
        this.dragging = false;
    }

    void setPercent(int percent) {
        this.value = (Math.clamp(percent, MINIMUM, MAXIMUM) - MINIMUM) / (double) (MAXIMUM - MINIMUM);
        this.updateMessage();
    }

    void step(int delta) {
        this.setPercent(this.percent() + delta);
        this.onChange.accept(this.percent());
    }

    private int percent() {
        return MINIMUM + (int) Math.round(this.value * (MAXIMUM - MINIMUM));
    }

    @Override
    protected void updateMessage() {
        Component value = Component.literal(this.percent() + "%");
        this.setMessage(this.name == null ? value : CommonComponents.optionNameValue(this.name, value));
    }

    @Override
    public void extractScrollingStringOverContents(ActiveTextCollector output, Component message, int margin) {
        Font font = Minecraft.getInstance().font;
        if (this.name == null || font.width(message) <= this.width - margin * 2) {
            super.extractScrollingStringOverContents(output, message, margin);
            return;
        }
        Component value = CommonComponents.optionNameValue(Component.empty(), Component.literal(this.percent() + "%"));
        int right = this.getRight() - margin;
        int split = right - font.width(value);
        output.acceptScrollingWithDefaultCenter(this.name, this.getX() + margin, split, this.getY(), this.getBottom());
        output.acceptScrollingWithDefaultCenter(value, split, right, this.getY(), this.getBottom());
    }

    @Override
    protected void applyValue() {
        this.setPercent(this.percent());
        this.onChange.accept(this.percent());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.canChangeValue && (event.isLeft() || event.isRight())) {
            int step = this.adjustments.scaleStep(event.modifiers());
            this.step(event.isLeft() ? -step : step);
            return true;
        }
        return super.keyPressed(event);
    }
}
