package net.zhaiji.shardui.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.zhaiji.shardui.client.key.HudModifiers;
import net.zhaiji.shardui.mixin.AbstractSliderButtonAccessor;

import java.time.Duration;
import java.util.function.IntConsumer;

final class ScaleSliderButton extends AbstractSliderButton {
    private final int minimum;
    private final int maximum;
    private boolean mixed;
    private final HudModifiers adjustments;
    private final IntConsumer onChange;
    private Component name;

    ScaleSliderButton(int left, int top, int width, int percent, HudModifiers adjustments, IntConsumer onChange) {
        this(left, top, width, percent, adjustments, onChange, 25, 400);
    }

    ScaleSliderButton(int left, int top, int width, int percent, HudModifiers adjustments, IntConsumer onChange, int minimum, int maximum) {
        super(left, top, width, 20, Component.empty(), 0.0);
        this.minimum = minimum;
        this.maximum = maximum;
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

    void mixed(boolean mixed) {
        this.mixed = mixed;
        updateMessage();
    }

    EditBox input() {
        EditBox input = new EditBox(Minecraft.getInstance().font, this.getX(), this.getY(), this.width, this.height, this.getMessage());
        input.setMaxLength(9);
        input.setFilter(value -> value.chars().allMatch(Character::isDigit));
        input.setValue(mixed ? "" : Integer.toString(this.percent()));
        input.setHighlightPos(0);
        return input;
    }

    int inputPercent(EditBox input) {
        String value = input.getValue();
        return value.isEmpty() ? this.percent() : Math.clamp(Integer.parseInt(value), minimum, maximum);
    }

    void startEditing() {
        ((AbstractSliderButtonAccessor) (Object) this).shardui$setCanChangeValue(true);
    }

    void setPercent(int percent) {
        this.value = (Math.clamp(percent, minimum, maximum) - minimum) / (double) (maximum - minimum);
        this.updateMessage();
    }

    void step(int delta) {
        this.setPercent(this.percent() + delta);
        this.onChange.accept(this.percent());
    }

    private int percent() {
        return minimum + (int) Math.round(this.value * (maximum - minimum));
    }

    @Override
    protected void updateMessage() {
        Component value = mixed ? HudPanel.text("opacity_mixed") : Component.literal(this.percent() + "%");
        this.setMessage(this.name == null ? value : CommonComponents.optionNameValue(this.name, value));
    }

    @Override
    protected void renderScrollingString(GuiGraphics graphics, Font font, int margin, int color) {
        if (mixed || this.name == null || font.width(this.getMessage()) <= this.width - margin * 2) {
            super.renderScrollingString(graphics, font, margin, color);
            return;
        }
        Component value = CommonComponents.optionNameValue(Component.empty(), Component.literal(this.percent() + "%"));
        int right = this.getRight() - margin;
        int split = right - font.width(value);
        renderScrollingString(graphics, font, this.name, this.getX() + margin, this.getY(), split, this.getBottom(), color);
        renderScrollingString(graphics, font, value, split, this.getY(), right, this.getBottom(), color);
    }

    @Override
    protected void applyValue() {
        this.mixed = false;
        this.setPercent(this.percent());
        this.onChange.accept(this.percent());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == InputConstants.KEY_LEFT || keyCode == InputConstants.KEY_RIGHT)
                && ((AbstractSliderButtonAccessor) (Object) this).shardui$canChangeValue()) {
            int step = adjustments.scaleStep(modifiers);
            this.step(keyCode == InputConstants.KEY_LEFT ? -step : step);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
