package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import net.zhaiji.shatter.mixin.AbstractSliderButtonAccessor;

import java.util.function.IntConsumer;

final class ScaleSliderButton extends AbstractSliderButton {
    private static final int MINIMUM = 25;
    private static final int MAXIMUM = 400;
    private final IntConsumer onChange;

    ScaleSliderButton(int left, int top, int width, int percent, IntConsumer onChange) {
        super(left, top, width, 20, Component.empty(), 0.0);
        this.onChange = onChange;
        this.setPercent(percent);
    }

    void startEditing() {
        ((AbstractSliderButtonAccessor) (Object) this).shatter$setCanChangeValue(true);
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
        this.setMessage(Component.translatable("shatter.scale.value", this.percent() + "%"));
    }

    @Override
    protected void applyValue() {
        this.setPercent(this.percent());
        this.onChange.accept(this.percent());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == InputConstants.KEY_LEFT || keyCode == InputConstants.KEY_RIGHT)
                && ((AbstractSliderButtonAccessor) (Object) this).shatter$canChangeValue()) {
            this.step(keyCode == InputConstants.KEY_LEFT ? -1 : 1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
