package net.zhaiji.shatter.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.zhaiji.shatter.client.key.KeyMappings;
import net.zhaiji.shatter.client.scale.GuiMetrics;
import net.zhaiji.shatter.client.scale.ScaleDraft;
import net.zhaiji.shatter.client.scale.ScaleDraft.Mode;
import net.zhaiji.shatter.client.scale.ScalePreview;
import net.zhaiji.shatter.client.scale.ScaleRules;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
import net.zhaiji.shatter.config.ShatterClientConfig;

import javax.annotation.Nullable;
import java.time.Duration;
import java.util.List;

import static net.zhaiji.shatter.client.screen.ScaleLabels.text;

public final class ScaleAdjustmentScreen extends Screen {
    private static final int NO_KEY = InputConstants.UNKNOWN.getValue();
    private static final ResourceLocation HOTBAR = ResourceLocation.withDefaultNamespace("hud/hotbar");
    @Nullable
    private final Screen parent;
    private final ScaleDraft draft;
    private String target;
    private boolean advanced;
    private int actionKey = NO_KEY;
    private ScaleSliderButton slider;
    private CycleButton<Mode> mode;
    private Button hold;
    private ScaleTargetList list;
    private Button defaultScale;
    private ScalePreview preview;
    private boolean previewDirty;
    private boolean holding;
    private Component heading;
    private Component warning;

    private ScaleAdjustmentScreen(@Nullable Screen parent, int guiSize) {
        super(text("title"));
        this.parent = parent;
        this.draft = ScaleRules.draft(parent, guiSize);
        this.target = this.draft.targets().getFirst();
        this.preview = ScalePreview.of(parent, this.draft, this.draft.match());
    }

    public static boolean open(@Nullable Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != parent || ScaleRuntime.preview(minecraft) != null || minecraft.getOverlay() != null
                || !ShatterClientConfig.SPEC.isLoaded() || parent == null && (minecraft.level == null || minecraft.player == null)) {
            return false;
        }
        ScaleAdjustmentScreen editor = new ScaleAdjustmentScreen(parent, minecraft.options.guiScale().get());
        if (parent == null) {
            minecraft.setScreen(editor);
        } else {
            minecraft.pushGuiLayer(editor);
        }
        return minecraft.screen == editor;
    }

    @Override
    protected void init() {
        this.holding = false;
        this.previewDirty = true;
        this.actionKey = NO_KEY;
        this.setDragging(false);
        int width = Math.min(308, this.width - 12);
        int left = (this.width - width) / 2;
        int half = (width - 8) / 2;
        int footer = this.height - 26;
        if (this.advanced) {
            this.heading = text("targets");
            boolean hasDefault = this.draft.targets().contains("gui");
            this.addSizeButton(false, 26, hasDefault ? left : this.width / 2 - half / 2, half);
            this.defaultScale = null;
            if (hasDefault) {
                Component label = text("default_value", ScaleLabels.percent(this.draft, "gui") + "%");
                this.defaultScale = this.addRenderableWidget(new ReleaseButton(Button.builder(label, button -> this.select("gui"))
                        .tooltip(Tooltip.create(ScaleLabels.details(this.draft, "gui", this.font)))
                        .bounds(left + width - half, 26, half, 20)));
                this.defaultScale.setTooltipDelay(Duration.ofMillis(450));
            }
            this.list = this.addRenderableWidget(new ScaleTargetList(this.minecraft, this.width, this.height, this.draft, this.target, this::select));
            this.addRenderableWidget(new ReleaseButton(Button.builder(CommonComponents.GUI_BACK, button -> this.select(this.target))
                    .bounds(this.width / 2 - 100, footer, 200, 20)));
            return;
        }

        Component name = ScaleLabels.name(this.draft, this.target);
        this.heading = this.target.equals("gui") ? name : text("adjust", name);
        boolean global = ScaleLabels.global(this.target);
        int top = Math.clamp(this.height / 6 - 2, 36, 48);
        boolean multipleTargets = this.draft.targets().size() > 1;
        if (!multipleTargets) {
            this.addSizeButton(this.parent == null, top, (this.width - half) / 2, half);
            top += 25;
        }
        this.slider = this.addRenderableWidget(new ScaleSliderButton(left + 24, top, width - 48,
                ScaleLabels.percent(this.draft, this.target), this::adjustPercent));
        this.addRenderableWidget(Button.builder(Component.literal("-"), button -> this.slider.step(-1)).bounds(left, top, 20, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("+"), button -> this.slider.step(1)).bounds(left + width - 20, top, 20, 20).build());
        this.mode = null;
        if (!global) {
            this.mode = this.addRenderableWidget(CycleButton.<Mode>builder(value -> ScaleLabels.mode(this.draft, this.target, value))
                    .withValues(() -> this.draft.canFollowGlobal(this.target), List.of(Mode.FOLLOW, Mode.INDEPENDENT),
                            List.of(Mode.FOLLOW, Mode.GLOBAL, Mode.INDEPENDENT))
                    .displayOnlyValue().withInitialValue(this.draft.mode(this.target))
                    .create(left, top + 25, width, 20, text("mode"), (button, value) -> {
                        this.draft.setMode(this.target, value);
                        this.updateSelection();
                    }));
            this.mode.setTooltipDelay(Duration.ofMillis(450));
        }
        int actions = top + (global ? 25 : 50);
        int resetWidth = multipleTargets ? (width - 8) / 3 : half;
        int previewLeft = multipleTargets ? left + resetWidth + 4 : left + width - half;
        int previewWidth = multipleTargets ? width - 2 * resetWidth - 8 : half;
        this.addRenderableWidget(Button.builder(text("reset"), button -> this.setValue(1.0))
                .bounds(left, actions, resetWidth, 20).tooltip(Tooltip.create(text(global ? "reset.tooltip" : "override.tooltip"))).build());
        this.hold = this.addRenderableWidget(Button.builder(text("preview"), button -> this.setHolding(true))
                .bounds(previewLeft, actions, previewWidth, 20).build());
        if (multipleTargets) {
            this.addRenderableWidget(new ReleaseButton(Button.builder(text("advanced"), button -> {
                this.advanced = true;
                this.rebuildWidgets();
            }).bounds(left + width - resetWidth, actions, resetWidth, 20)));
        }
        this.addRenderableWidget(new ReleaseButton(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose())
                .bounds(left, footer, half, 20)));
        this.addRenderableWidget(new ReleaseButton(Button.builder(CommonComponents.GUI_DONE, button -> this.apply())
                .bounds(left + width - half, footer, half, 20)));
        this.updateSelection();
    }

    private void addSizeButton(boolean hud, int top, int left, int width) {
        AbstractWidget button = ScaleOptions.sizeButton(this.minecraft, hud, this.draft.size(hud), value -> {
            this.draft.setSize(hud, value);
            this.previewDirty = true;
        });
        button.setPosition(left, top);
        button.setWidth(width);
        this.addRenderableWidget(button);
    }

    @Override
    protected void setInitialFocus() {
        if (this.advanced) {
            this.setInitialFocus(this.target.equals("gui") ? this.defaultScale : this.list);
        } else {
            this.setInitialFocus(this.slider);
            this.slider.startEditing();
        }
    }

    @Override
    public void setFocused(@Nullable GuiEventListener listener) {
        if (this.getFocused() != listener) {
            this.setDragging(false);
            if (this.getFocused() instanceof ScaleTargetList targets) {
                targets.setFocused(null);
            }
        }
        super.setFocused(listener);
    }

    @Override
    public Component getNarrationMessage() {
        if (this.heading == null) {
            return this.title;
        }
        return !this.advanced && this.mode != null ? this.heading.copy().append(". ").append(this.mode.getMessage()) : this.heading;
    }

    private void select(String key) {
        this.target = key;
        this.advanced = false;
        this.rebuildWidgets();
    }

    private void adjustPercent(int percent) {
        if (percent != ScaleLabels.percent(this.draft, this.target)) {
            this.setValue(percent / 100.0);
        }
    }

    private void setValue(double multiplier) {
        this.draft.set(this.target, multiplier);
        this.updateSelection();
    }

    private void updateSelection() {
        this.previewDirty = true;
        this.slider.setPercent(ScaleLabels.percent(this.draft, this.target));
        if (this.mode != null) {
            this.mode.setValue(this.draft.mode(this.target));
            this.mode.setTooltip(Tooltip.create(ScaleLabels.modeHint(this.draft, this.target)));
        }
        String active = this.draft.match();
        int priority = this.draft.targets().indexOf(active);
        boolean shadowed = priority >= 0 && priority < this.draft.targets().indexOf(this.target);
        this.warning = shadowed ? text("shadowed", ScaleLabels.name(this.draft, active)) : null;
    }

    public ScalePreview preview() {
        return this.preview;
    }

    public boolean isPreviewing() {
        return this.holding;
    }

    public void cancelInteraction() {
        this.actionKey = NO_KEY;
        this.setDragging(false);
        if (this.holding) {
            this.setHolding(false);
        }
    }

    private void setHolding(boolean holding) {
        this.holding = holding;
        this.updatePreview();
    }

    @Override
    public void tick() {
        if (this.previewDirty && this.minecraft.screen == this) {
            this.updatePreview();
        }
    }

    private void updatePreview() {
        this.previewDirty = false;
        String source = this.holding ? this.target : this.draft.match();
        ScalePreview next = ScalePreview.of(this.parent, this.draft, source);
        if (!next.equals(this.preview)) {
            this.preview = next;
            ScaleRuntime.refresh(this.minecraft);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.holding) {
            this.renderHudExample(graphics);
            return;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        AbstractWidget.renderScrollingString(graphics, this.font, this.heading, 8, 0, this.width - 8, this.advanced ? 24 : 32, 0xFFFFFF);
        if (!this.advanced && this.warning != null) {
            int top = this.hold.getBottom() + 4;
            AbstractWidget.renderScrollingString(graphics, this.font, this.warning, 8, top, this.width - 8, top + 17, 0xFFFFA0);
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.flush();
        this.renderBlurredBackground(partialTick);
        this.renderMenuBackground(graphics);
        if (!this.advanced) {
            graphics.fill(0, 32, this.width, this.height - 32, 0x64000000);
            boolean inWorld = this.minecraft.level != null;
            renderMenuBackgroundTexture(graphics, inWorld ? INWORLD_HEADER_SEPARATOR : HEADER_SEPARATOR, 0, 30, 0, 0, this.width, 2);
            renderMenuBackgroundTexture(graphics, inWorld ? INWORLD_FOOTER_SEPARATOR : FOOTER_SEPARATOR, 0, this.height - 32, 0, 0, this.width, 2);
        }
    }

    private void renderHudExample(GuiGraphics graphics) {
        if (this.parent != null || !this.minecraft.options.hideGui) {
            return;
        }
        graphics.fill(0, 0, this.width, this.height, 0xDA101016);
        GuiMetrics metrics = this.preview.metrics(this.minecraft, true);
        ScaleRuntime.draw(graphics, metrics, () -> graphics.blitSprite(HOTBAR, metrics.width() / 2 - 91, metrics.height() / 2 - 10, 182, 22));
        graphics.drawCenteredString(this.font, text("example"), this.width / 2, 10, 0xFFFFFF);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return this.holding || this.actionKey != NO_KEY || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.holding) {
            if (button == 0 && this.actionKey == NO_KEY) {
                this.setDragging(false);
                this.setHolding(false);
            }
            return true;
        }
        return button == 0 && this.isDragging() && super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return this.holding || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (KeyMappings.OPEN_SCALE_SCREEN.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode))) {
            return false;
        }
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.actionKey = keyCode;
            return true;
        }
        if (this.holding || this.actionKey != NO_KEY) {
            return true;
        }
        if (CommonInputs.selected(keyCode)) {
            this.actionKey = keyCode;
            if (!this.advanced && this.getFocused() == this.slider) {
                return this.slider.keyPressed(keyCode, scanCode, modifiers);
            }
            if (!this.advanced && this.getFocused() == this.hold) {
                this.setHolding(true);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode != this.actionKey || keyCode == NO_KEY) {
            return super.keyReleased(keyCode, scanCode, modifiers);
        }
        this.actionKey = NO_KEY;
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.onClose();
        } else if (this.holding) {
            this.setHolding(false);
        } else if (!this.advanced && this.getFocused() == this.slider) {
            return true;
        } else {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        return true;
    }

    private void apply() {
        if (this.minecraft.screen != this) {
            return;
        }
        boolean changed = this.draft.changed() && ShatterClientConfig.SPEC.isLoaded();
        if (changed) {
            ScaleRules.save(this.draft);
            if (this.draft.guiSizeChanged()) {
                this.minecraft.options.guiScale().set(this.draft.size(false));
                this.minecraft.options.save();
            }
        }
        if (this.minecraft.screen == this) {
            this.minecraft.popGuiLayer();
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft.screen != this) {
            return;
        }
        if (this.advanced) {
            this.select(this.target);
        } else {
            this.cancel();
        }
    }

    public void cancel() {
        if (this.minecraft.screen == this) {
            this.minecraft.popGuiLayer();
        }
    }

    @Override
    public void removed() {
        if (this.parent != null) {
            this.parent.setDragging(false);
        }
    }

    private static final class ReleaseButton extends Button {
        private ReleaseButton(Builder builder) {
            super(builder);
        }

        @Override
        public void onClick(double mouseX, double mouseY, int button) {
            // 只有这次按下未被切焦或弹层中断时，页面才会转发松键。
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            if (this.isMouseOver(mouseX, mouseY)) {
                this.onPress();
            }
        }
    }
}
