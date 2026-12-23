package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.zhaiji.shatter.client.hud.HudProfiles;
import net.zhaiji.shatter.client.hud.HudProfiles.Effect;
import net.zhaiji.shatter.client.hud.HudTransform;
import net.zhaiji.shatter.client.hud.HudTransition;
import net.zhaiji.shatter.client.hud.HudTransition.Appearance;
import net.zhaiji.shatter.mixin.AbstractSliderButtonAccessor;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Locale;

import static net.zhaiji.shatter.client.hud.HudProfiles.DURATION_STEP_MILLIS;
import static net.zhaiji.shatter.client.hud.HudProfiles.MAX_DURATION_MILLIS;
import static net.zhaiji.shatter.client.hud.HudProfiles.MIN_DURATION_MILLIS;
import static net.zhaiji.shatter.client.screen.HudProfilesScreen.text;

final class HudProfileEffects {
    private static final ResourceLocation HEART = ResourceLocation.withDefaultNamespace("hud/heart/full");
    private static final ResourceLocation CONTAINER = ResourceLocation.withDefaultNamespace("hud/heart/container");
    private static final int STEPS = (MAX_DURATION_MILLIS - MIN_DURATION_MILLIS) / DURATION_STEP_MILLIS;
    private final HudProfilesScreen screen;
    private Effect effect = HudProfiles.effect();
    private int durationMillis = HudProfiles.durationMillis();
    private DurationSlider slider;
    private boolean towardsRight = this.effect != Effect.NONE;
    private long started = Util.getMillis();

    HudProfileEffects(HudProfilesScreen screen) {
        this.screen = screen;
    }

    void show() {
        boolean compact = this.screen.height < 130;
        int rows = compact ? 4 : this.screen.height < 184 ? 5 : 6;
        this.screen.form(rows);
        this.screen.header(text("effects"), text("effects.hint"));
        var choices = CycleButton.<Effect>builder(value -> text("effects." + value.name().toLowerCase(Locale.ROOT)))
                .withValues(Effect.values()).withInitialValue(this.effect);
        var selector = this.screen.cycle(rows - 1, text("effects.type"), choices, this::select);
        this.slider = new DurationSlider(selector);
        this.slider.visible = this.effect != Effect.NONE;
        this.screen.widget(this.slider);
        var replay = this.screen.button(compact ? 0 : 1, 0, compact ? 3 : 1, text("effects.replay"), this::replay);
        this.screen.draw((graphics, mouseX, mouseY, partialTick) -> {
            int top = (this.slider.visible ? this.slider.getBottom() : selector.getBottom()) + 4;
            this.preview(graphics, selector.getX(), top, selector.getWidth(), replay.getY() - 4 - top);
        });
        int columns = compact ? 3 : 2;
        this.screen.button(0, columns - 2, columns, CommonComponents.GUI_CANCEL, this.screen::onClose);
        this.screen.button(0, columns - 1, columns, CommonComponents.GUI_DONE, this::save);
    }

    private void select(Effect effect) {
        this.effect = effect;
        this.slider.visible = effect != Effect.NONE;
        if (!this.slider.visible && this.slider.isFocused()) {
            this.screen.setFocused(null);
            this.screen.setDragging(false);
        }
        this.replay();
    }

    private void save() {
        int duration = this.effect == Effect.NONE ? HudProfiles.durationMillis() : this.durationMillis;
        if (this.effect != HudProfiles.effect() || duration != HudProfiles.durationMillis()) {
            HudProfiles.setEffect(this.effect, duration);
        }
        this.screen.onClose();
    }

    private String seconds() {
        return BigDecimal.valueOf(this.durationMillis, 3).stripTrailingZeros().toPlainString();
    }

    private void inputDuration() {
        this.screen.prompt(text("effects"), text("effects.seconds"), text("effects.range"), this.seconds(), 8, value -> {
            if (!value.matches("[0-9]+(?:[.,][0-9]*)?")) {
                this.screen.notice(text("effects.range"));
                return;
            }
            BigDecimal milliseconds = new BigDecimal(value.replace(',', '.')).movePointRight(3);
            if (milliseconds.compareTo(BigDecimal.valueOf(MIN_DURATION_MILLIS)) < 0
                    || milliseconds.compareTo(BigDecimal.valueOf(MAX_DURATION_MILLIS)) > 0
                    || milliseconds.remainder(BigDecimal.valueOf(DURATION_STEP_MILLIS)).signum() != 0) {
                this.screen.notice(text("effects.range"));
                return;
            }
            this.durationMillis = milliseconds.intValueExact();
            this.screen.onClose();
            this.replay();
        });
    }

    private void replay() {
        this.towardsRight = !this.towardsRight;
        this.started = Util.getMillis();
    }

    private static Appearance hearts(double center, double middle, double scale) {
        return new Appearance(new HudTransform(scale, center - 40.5 * scale, middle - 4.5 * scale), 1);
    }

    private void preview(GuiGraphics graphics, int left, int top, int width, int height) {
        graphics.fill(left, top, left + width, top + height, 0x80000000);
        double middle = top + height / 2.0;
        double limit = Math.min((height - 2) / 9.0, width / 162.0);
        Appearance small = hearts(left + width * 0.25, middle, Math.min(1, limit));
        Appearance large = hearts(left + width * 0.75, middle, Math.min(1.5, limit));
        double progress = Math.clamp((Util.getMillis() - this.started) / (double) this.durationMillis, 0, 1);
        Appearance sample = HudTransition.interpolate(this.effect, progress, this.towardsRight ? small : large, this.towardsRight ? large : small);
        float scale = (float) sample.transform().scale();
        float alpha = (float) sample.opacity();
        var sprites = Minecraft.getInstance().getGuiSprites();
        var container = sprites.getSprite(CONTAINER);
        var heart = sprites.getSprite(HEART);
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(sample.transform().offsetX(), sample.transform().offsetY(), 0);
            graphics.pose().scale(scale, scale, 1.0F);
            for (int index = 0; index < 10; index++) {
                graphics.blit(index * 8, 0, 0, 9, 9, container, 1, 1, 1, alpha);
                graphics.blit(index * 8, 0, 0, 9, 9, heart, 1, 1, 1, alpha);
            }
        } finally {
            graphics.pose().popPose();
        }
    }

    private final class DurationSlider extends AbstractSliderButton {
        DurationSlider(CycleButton<Effect> selector) {
            super(selector.getX(), selector.getBottom() + 4, selector.getWidth(), selector.getHeight(), Component.empty(), 0);
            this.updateMessage();
            this.setTooltip(Tooltip.create(text("effects.input_hint")));
            this.setTooltipDelay(Duration.ofMillis(450));
        }

        @Override
        protected void updateMessage() {
            this.value = (durationMillis - MIN_DURATION_MILLIS) / (double) (MAX_DURATION_MILLIS - MIN_DURATION_MILLIS);
            this.setMessage(text("effects.duration", seconds()));
        }

        @Override
        protected void applyValue() {
            durationMillis = MIN_DURATION_MILLIS + (int) Math.round(this.value * STEPS) * DURATION_STEP_MILLIS;
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            super.onRelease(mouseX, mouseY);
            replay();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == InputConstants.MOUSE_BUTTON_RIGHT && this.isMouseOver(mouseX, mouseY)) {
                Minecraft minecraft = Minecraft.getInstance();
                // 原版容器在点击分发后设置焦点，等它完成再打开输入框。
                minecraft.tell(() -> {
                    if (minecraft.screen == screen && screen.getFocused() == this && this.visible) {
                        inputDuration();
                    }
                });
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if ((keyCode == InputConstants.KEY_LEFT || keyCode == InputConstants.KEY_RIGHT)
                    && ((AbstractSliderButtonAccessor) (Object) this).shatter$canChangeValue()) {
                int step = keyCode == InputConstants.KEY_LEFT ? -DURATION_STEP_MILLIS : DURATION_STEP_MILLIS;
                durationMillis = Math.clamp(durationMillis + step, MIN_DURATION_MILLIS, MAX_DURATION_MILLIS);
                this.updateMessage();
                replay();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
    }
}
