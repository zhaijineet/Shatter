package net.zhaiji.shardui.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.zhaiji.shardui.client.event.ClientEventHandler;
import net.zhaiji.shardui.client.hud.HudCapture;
import net.zhaiji.shardui.client.hud.HudLayout;
import net.zhaiji.shardui.client.hud.HudProfile;
import net.zhaiji.shardui.client.hud.HudProfiles;
import net.zhaiji.shardui.client.key.HudModifiers;
import net.zhaiji.shardui.client.key.KeyMappings;
import net.zhaiji.shardui.client.scale.GuiMetrics;
import net.zhaiji.shardui.client.scale.ScaleDraft;
import net.zhaiji.shardui.client.scale.ScaleDraft.Mode;
import net.zhaiji.shardui.client.scale.ScalePreview;
import net.zhaiji.shardui.client.scale.ScaleRules;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import net.zhaiji.shardui.config.ShardUIClientConfig;

import javax.annotation.Nullable;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static net.zhaiji.shardui.client.screen.ScaleLabels.text;

public final class ScaleAdjustmentScreen extends Screen {
    private static final int NO_KEY = InputConstants.UNKNOWN.getValue();
    private static final ResourceLocation HOTBAR = ResourceLocation.withDefaultNamespace("hud/hotbar");
    @Nullable
    private final Screen parent;
    private ScaleDraft draft;
    private final int originalHudSize;
    private final Map<String, ScaleDraft> profileDrafts = new LinkedHashMap<>();
    private record ProfileEdit(ScaleAdjustmentScreen outer, HudProfilesScreen owner) {}
    @Nullable
    private final ProfileEdit edit;
    private HudProfile profile;
    private Button profileButton;
    private Component profileStatus;
    private boolean previousPressed;
    private final HudModifiers modifiers = new HudModifiers();
    private String target;
    private boolean choosingTarget;
    private int actionKey = NO_KEY;
    private ScaleSliderButton slider;
    private EditBox input;
    private CycleButton<Mode> mode;
    private Button reset;
    private Button hold;
    private ScaleTargetList list;
    private Button defaultScale;
    private ScalePreview preview;
    private boolean previewDirty;
    private InputConstants.Key previewKey;
    private Component heading;
    private Component warning;
    private HudEditor editor;
    private boolean editingLayout;
    private boolean active;

    private ScaleAdjustmentScreen(@Nullable Screen parent, int guiSize) {
        super(text("title"));
        this.parent = parent;
        this.edit = null;
        this.draft = ScaleRules.draft(parent, guiSize);
        this.originalHudSize = this.draft.size(true);
        if (parent == null) {
            this.profile = HudProfiles.current();
            this.profileDrafts.put(this.profile.id(), this.draft);
        }
        this.target = this.draft.targets().getFirst();
        this.preview = ScalePreview.of(parent, this.draft, this.draft.match());
    }

    private ScaleAdjustmentScreen(ProfileEdit edit, HudProfile profile) {
        super(text("editing", HudProfilesScreen.name(profile)));
        this.parent = null;
        this.edit = edit;
        this.profile = profile;
        this.originalHudSize = edit.outer.draft.size(true);
        this.draft = ScaleRules.hudDraft(edit.outer.draft.size(false), this.originalHudSize, profile.multiplier());
        this.target = "hud";
        this.draft.set(this.target, edit.outer.profileMultiplier(profile));
        this.profileDrafts.put(profile.id(), this.draft);
        this.preview = ScalePreview.of(null, this.draft, this.target);
    }

    void editProfile(HudProfilesScreen owner, String id) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == owner) {
            minecraft.setScreen(new ScaleAdjustmentScreen(new ProfileEdit(this, owner), HudProfiles.get(id)));
        }
    }

    public static boolean open(@Nullable Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != parent || ScaleRuntime.preview(minecraft) != null || minecraft.getOverlay() != null
                || !ShardUIClientConfig.SPEC.isLoaded() || parent == null && (minecraft.level == null || minecraft.player == null)) {
            return false;
        }
        ScaleAdjustmentScreen editor = new ScaleAdjustmentScreen(parent, minecraft.options.guiScale().get());
        if (parent == null) {
            HudCapture.ProfileReturn destination = HudCapture.profileReturn();
            if (destination != null) {
                editor = editor.resumeProfile(destination);
            }
            minecraft.setScreen(editor);
            if (destination != null && minecraft.screen == editor) {
                HudCapture.returned();
            }
        } else {
            minecraft.pushGuiLayer(editor);
        }
        return minecraft.screen == editor;
    }

    private ScaleAdjustmentScreen resumeProfile(HudCapture.ProfileReturn destination) {
        HudProfile target = null;
        for (HudProfile profile : HudProfiles.all()) {
            ScaleDraft saved = destination.drafts().get(profile.id());
            if (saved != null) {
                saved.resumeHudSize(this.originalHudSize, destination.hudSizeOverride());
                this.profileDrafts.put(profile.id(), saved);
            }
            if (profile.id().equals(destination.id())) {
                target = profile;
            }
        }
        this.draft.resumeHudSize(this.originalHudSize, destination.hudSizeOverride());
        this.syncProfile();
        return target == null ? this : new ScaleAdjustmentScreen(new ProfileEdit(this, new HudProfilesScreen(this)), target);
    }

    @Override
    protected void init() {
        this.draft.endDrag(false);
        this.modifiers.clear();
        this.input = null;
        this.previewKey = null;
        this.previousPressed = false;
        this.previewDirty = true;
        this.actionKey = NO_KEY;
        this.active = this.minecraft.isWindowActive();
        this.setDragging(false);
        if (this.editingLayout) {
            // 只登记导航和旁白，绘制与输入仍由编辑器按当前手势分发。
            this.setFocused(this.addWidget(this.editor.init(this.width, this.height)));
            return;
        }
        int width = Math.min(310, this.width - 12);
        int left = (this.width - width) / 2;
        int half = (width - 10) / 2;
        int footer = this.height - 26;
        if (this.choosingTarget) {
            this.heading = text("targets");
            boolean hasDefault = this.draft.targets().contains("gui");
            this.addSizeButton(false, 26, left, hasDefault ? half : width);
            this.defaultScale = null;
            if (hasDefault) {
                Component label = text("default_value", ScaleLabels.percent(this.draft, "gui") + "%");
                this.defaultScale = this.addRenderableWidget(new ReleaseButton(Button.builder(label, button -> this.select("gui"))
                        .bounds(left + width - half, 26, half, 20)));
            }
            this.list = this.addRenderableWidget(new ScaleTargetList(this.minecraft, this.width, this.height, this.draft, this.target, this::select));
            this.addRenderableWidget(new ReleaseButton(Button.builder(CommonComponents.GUI_BACK, button -> this.select(this.target))
                    .bounds(this.width / 2 - 100, footer, 200, 20)));
            return;
        }

        boolean hud = this.parent == null;
        this.heading = this.edit == null ? text("adjust", hud ? text("hud") : Component.literal("GUI")) : this.title;
        int top = Math.clamp(this.height / 6 - 2, 36, 48);
        if (hud && this.edit == null) {
            boolean automatic = HudProfiles.automatic();
            Component name = HudProfilesScreen.name(this.profile);
            this.profileStatus = text("hud_profile", automatic ? text("hud_automatic", name) : name);
            this.profileButton = null;
            if (!automatic) {
                this.profileButton = this.addRenderableWidget(new ReleaseButton(Button.builder(this.profileStatus, button -> this.cycleProfile(1))
                        .bounds(left, top, width, 20)));
                this.profileButton.active = HudProfiles.writable() && HudProfiles.all().size() > 1;
                if (this.profileButton.active) {
                    this.profileButton.setTooltip(Tooltip.create(text("cycle_hint")));
                }
            }
            top += 25;
        }
        if (!hud && this.draft.targets().size() > 1) {
            this.addRenderableWidget(new ReleaseButton(Button.builder(text("choose"), button -> {
                this.choosingTarget = true;
                this.rebuildWidgets();
            }).bounds(left, top, width, 20)));
        } else if (this.edit == null) {
            this.addSizeButton(hud, top, left, width);
        }
        this.slider = this.addRenderableWidget(new ScaleSliderButton(left, top + 25, width,
                ScaleLabels.percent(this.draft, this.target), this.modifiers, this::adjustPercent));
        this.slider.label(hud ? text("percent") : ScaleLabels.name(this.draft, this.target));
        this.mode = null;
        int actions = top + 50;
        if (!hud && !ScaleLabels.global(this.target)) {
            this.mode = this.addRenderableWidget(CycleButton.<Mode>builder(value -> ScaleLabels.mode(this.draft, this.target, value))
                    .withValues(() -> this.draft.canFollowGlobal(this.target), List.of(Mode.FOLLOW, Mode.INDEPENDENT),
                            List.of(Mode.FOLLOW, Mode.GLOBAL, Mode.INDEPENDENT))
                    .displayOnlyValue().withInitialValue(this.draft.mode(this.target))
                    .create(left, actions, width, 20, text("mode"), (button, value) -> {
                        this.draft.setMode(this.target, value);
                        this.updateSelection();
                        if (value != Mode.INDEPENDENT) {
                            this.setFocused(this.mode);
                        }
                    }));
            actions += 25;
        }
        this.reset = this.addRenderableWidget(Button.builder(text("reset"), button -> this.adjustPercent(100))
                .bounds(left, actions, half, 20).build());
        this.hold = this.addRenderableWidget(Button.builder(text("preview"), button ->
                        this.setPreviewKey(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_LEFT)))
                .bounds(left + width - half, actions, half, 20).build());
        if (!KeyMappings.PREVIEW.isUnbound()) {
            this.hold.setTooltip(Tooltip.create(text("preview_hint", KeyMappings.PREVIEW.getTranslatedKeyMessage())));
            this.hold.setTooltipDelay(Duration.ofMillis(450));
        }
        if (hud) {
            if (this.edit == null) {
                this.addRenderableWidget(new ReleaseButton(Button.builder(HudProfilesScreen.text("title"), button -> {
                    this.cancelInteraction();
                    this.minecraft.setScreen(new HudProfilesScreen(this));
                }).bounds(left, actions + 25, half, 20)));
            }
            int layoutWidth = this.edit == null ? half : width;
            this.addRenderableWidget(new ReleaseButton(Button.builder(Component.translatable("shardui.layout.open"), button -> {
                this.updatePreview();
                this.editor = new HudEditor(this.profile, this.edit != null, this::leaveLayout);
                this.editingLayout = true;
                this.rebuildWidgets();
            }).bounds(left + width - layoutWidth, actions + 25, layoutWidth, 20)));
        }
        this.addRenderableWidget(new ReleaseButton(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose())
                .bounds(left, footer, half, 20)));
        this.addRenderableWidget(new ReleaseButton(Button.builder(CommonComponents.GUI_DONE, button -> this.apply())
                .bounds(left + width - half, footer, half, 20)));
        this.updateSelection();
    }

    private void cycleProfile(int direction) {
        try {
            HudProfiles.use(HudProfiles.adjacentId(direction));
        } catch (IllegalArgumentException | IllegalStateException failure) {
            this.warning = text("switch_failed");
            return;
        }
        this.syncProfile();
        this.rebuildWidgets();
        this.setFocused(this.profileButton);
    }

    private void addSizeButton(boolean hud, int top, int left, int width) {
        AbstractWidget button = ScaleOptions.sizeButton(this.minecraft, hud, this.draft.size(hud), value -> {
            this.draft.setSize(hud, value);
            this.previewDirty = true;
            if (hud) {
                this.warning = this.hudScope();
            }
        });
        button.setPosition(left, top);
        button.setWidth(width);
        this.addRenderableWidget(button);
    }

    @Override
    protected void setInitialFocus() {
        if (this.editingLayout) {
            return;
        }
        if (this.choosingTarget) {
            this.setInitialFocus(this.target.equals("gui") ? this.defaultScale : this.list);
        } else if (this.slider.active) {
            this.setInitialFocus(this.slider);
            this.slider.startEditing();
        } else {
            this.setInitialFocus(this.mode);
        }
    }

    @Override
    public void setFocused(@Nullable GuiEventListener listener) {
        if (this.getFocused() != listener) {
            if (this.input != null && this.getFocused() == this.input) {
                this.removeWidget(this.input);
                this.input = null;
                this.slider.visible = true;
            } else if (this.isDragging() && this.getFocused() == this.slider) {
                this.draft.endDrag(false);
                this.updateSelection();
            } else if (this.getFocused() instanceof ScaleTargetList targets) {
                targets.setFocused(null);
            }
            this.setDragging(false);
        }
        super.setFocused(listener);
    }

    @Override
    public Component getNarrationMessage() {
        if (this.editingLayout) {
            return this.editor.narrationTitle();
        }
        if (this.heading == null) {
            return this.title;
        }
        if (this.parent == null) {
            Component profile = this.profileStatus == null ? this.heading : CommonComponents.joinForNarration(this.heading, this.profileStatus);
            return this.warning == null ? profile : CommonComponents.joinForNarration(profile, this.warning);
        }
        return !this.choosingTarget && this.mode != null ? this.heading.copy().append(". ").append(this.mode.getMessage()) : this.heading;
    }

    private void select(String key) {
        this.target = key;
        this.choosingTarget = false;
        this.rebuildWidgets();
    }

    private void adjustPercent(int percent) {
        if (percent != ScaleLabels.percent(this.draft, this.target)) {
            this.draft.set(this.target, percent / 100.0);
            this.updateSelection();
        }
    }

    private void updateSelection() {
        this.previewDirty = true;
        int percent = ScaleLabels.percent(this.draft, this.target);
        this.slider.setPercent(percent);
        boolean independent = this.mode == null || this.draft.mode(this.target) == Mode.INDEPENDENT;
        this.slider.active = independent;
        this.slider.setTooltip(Tooltip.create(independent ? text("input_hint") : text("following_hint")));
        this.reset.active = independent && percent != 100;
        this.reset.setTooltip(independent ? null : Tooltip.create(text("following_hint")));
        if (this.mode != null) {
            this.mode.setValue(this.draft.mode(this.target));
        }
        if (this.parent == null) {
            this.warning = this.hudScope();
            return;
        }
        String active = this.draft.match();
        int priority = this.draft.targets().indexOf(active);
        boolean usesGlobal = this.target.equals("gui") && this.draft.mode(active) == Mode.GLOBAL;
        boolean shadowed = !usesGlobal && priority >= 0 && priority < this.draft.targets().indexOf(this.target);
        this.warning = shadowed ? text("shadowed", ScaleLabels.name(this.draft, active)) : null;
    }

    @Nullable
    private Component hudScope() {
        Component size = this.draft.hudSizeChanged() && HudProfiles.all().size() > 1 ? text("all_profiles") : null;
        if (this.profileDrafts.size() < 2) {
            return size;
        }
        List<HudProfile> profiles = this.changedProfiles();
        if (profiles.isEmpty() || profiles.size() == 1 && this.draft.changed("hud")) {
            return size;
        }
        Component scales = profiles.size() > 1 ? text("profiles_changed", profiles.size()) : this.scaleChange(profiles.getFirst());
        return size == null ? scales : size.copy().append(" ").append(scales);
    }

    private void finishInput(boolean apply) {
        if (apply) {
            this.adjustPercent(this.slider.inputPercent(this.input));
        }
        this.setFocused(this.slider);
        this.slider.startEditing();
    }

    public boolean editingLayout() {
        return this.editingLayout;
    }

    public List<String> hudPreviews() {
        return this.editingLayout && this.editor != null && !this.editor.previewing() ? this.editor.selection() : List.of();
    }

    @Nullable
    public HudLayout hudLayout() {
        if (this.editor != null) {
            return this.editor.layout();
        }
        return this.edit == null ? null : this.profile.layout();
    }

    boolean scaleChanged() {
        return this.draft.changed() || this.profileDrafts.values().stream().anyMatch(value -> value.changed("hud"));
    }

    double profileMultiplier(HudProfile profile) {
        ScaleDraft cached = this.profileDrafts.get(profile.id());
        return cached == null ? profile.multiplier() : cached.value("hud");
    }

    boolean scaleChanged(String id) {
        ScaleDraft profile = this.profileDrafts.get(id);
        return profile != null && profile.changed("hud");
    }

    List<Component> scaleChanges() {
        List<Component> changes = new ArrayList<>();
        if (this.draft.hudSizeChanged()) {
            changes.add(text("change", text("global_hud_size"), ScaleOptions.sizeLabel(this.originalHudSize),
                    ScaleOptions.sizeLabel(this.draft.size(true))));
        }
        for (HudProfile profile : this.changedProfiles()) {
            changes.add(this.scaleChange(profile));
        }
        return changes;
    }

    private List<HudProfile> changedProfiles() {
        return HudProfiles.all().stream().filter(profile -> this.scaleChanged(profile.id())).toList();
    }

    Component scaleChange(HudProfile profile) {
        return text("change", HudProfilesScreen.name(profile), HudProfilesScreen.scale(profile.multiplier()),
                HudProfilesScreen.scale(this.profileMultiplier(profile)));
    }

    boolean saveScaleDraft(String id) {
        if (!this.scaleChanged(id)) {
            return true;
        }
        if (!HudProfiles.saveMultipliers(Map.of(id, this.profileDrafts.get(id).value("hud")))) {
            return false;
        }
        this.profilesModified(id);
        return true;
    }

    private boolean saveHudDrafts(@Nullable HudLayout layout) {
        if (this.edit == null && !HudProfiles.current().id().equals(this.profile.id())) {
            return false;
        }
        Map<String, Double> changes = new LinkedHashMap<>();
        this.profileDrafts.forEach((id, profile) -> {
            if (profile.changed("hud")) {
                changes.put(id, profile.value("hud"));
            }
        });
        int previousSize = ScaleRules.hudSize();
        if (this.draft.hudSizeChanged() && !ScaleRules.setHudSize(this.draft.size(true))) {
            return false;
        }
        if (!HudProfiles.saveMultipliers(changes, this.profile.id(), layout)) {
            if (this.draft.hudSizeChanged() && !ScaleRules.setHudSize(previousSize)) {
                this.warning = text("size_rollback_failed");
            }
            return false;
        }
        return true;
    }

    void profilesModified(String id) {
        ScaleDraft cached = this.profileDrafts.get(id);
        if (cached != null) {
            cached.acceptHudMultiplier(HudProfiles.get(id).multiplier());
        }
        if (id.equals(this.profile.id())) {
            this.syncProfile();
        }
    }

    void profileDeleted(String id) {
        this.profileDrafts.remove(id);
        this.syncProfile();
    }

    void syncProfile() {
        int size = this.draft.size(true);
        HudProfile current = HudProfiles.current();
        if (!this.profile.id().equals(current.id())) {
            ClientEventHandler.clearProfileMessage();
        }
        this.profile = current;
        this.draft = this.profileDrafts.computeIfAbsent(this.profile.id(), id ->
                ScaleRules.hudDraft(this.draft.size(false), this.originalHudSize, this.profile.multiplier()));
        this.draft.syncHudSize(size);
        this.preview = ScalePreview.of(null, this.draft, this.draft.match());
    }

    void leaveForTools(boolean save, int captureSeconds) {
        startCapture(save, save, captureSeconds);
    }

    void captureWithLayoutOnly(int seconds) {
        startCapture(true, false, seconds);
    }

    private void startCapture(boolean saveLayout, boolean saveScale, int seconds) {
        if (minecraft.screen != this || parent != null || !editingLayout || seconds < 0) {
            return;
        }
        HudLayout layout = saveLayout && editor.changed() ? editor.layout() : null;
        boolean saved = editor.canSaveProfile() && (saveScale ? this.saveHudDrafts(layout)
                : layout == null || ScaleRules.saveLayout(this.profile.id(), layout));
        if (!saved) {
            editor.notify(layout == null ? text("save_failed") : HudPanel.text("save_failed"));
            return;
        }
        cancelInteraction();
        minecraft.setScreen(null);
        if (minecraft.screen == null && minecraft.level != null) {
            HudCapture.ProfileReturn destination = null;
            if (this.edit != null) {
                if (saveScale && (this.scaleChanged(this.profile.id()) || this.edit.outer.scaleChanged(this.profile.id()))) {
                    this.edit.outer.profilesModified(this.profile.id());
                }
                destination = new HudCapture.ProfileReturn(this.profile.id(), this.edit.outer.draft.hudSizeOverride(),
                        Map.copyOf(this.edit.outer.profileDrafts));
            }
            HudCapture.start(seconds, editor.captureTarget(), destination);
        }
    }

    private void leaveLayout() {
        this.cancelInteraction();
        this.editingLayout = false;
        this.editor = null;
        this.profile = HudProfiles.all().stream().filter(profile -> profile.id().equals(this.profile.id())).findFirst().orElse(this.profile);
        this.rebuildWidgets();
    }

    public ScalePreview preview() {
        return this.preview;
    }

    public boolean isPreviewing() {
        return this.previewKey != null;
    }

    public void cancelInteraction() {
        this.actionKey = NO_KEY;
        this.previousPressed = false;
        this.modifiers.clear();
        if (this.editingLayout) {
            this.editor.cancelInteraction();
        } else if (this.input != null) {
            this.finishInput(false);
        } else if (this.isDragging() && this.getFocused() == this.slider) {
            this.draft.endDrag(false);
            this.updateSelection();
        }
        this.setDragging(false);
        if (this.isPreviewing()) {
            this.setPreviewKey(null);
        }
    }

    private void setPreviewKey(@Nullable InputConstants.Key key) {
        this.previewKey = key;
        this.updatePreview();
    }

    @Override
    public void tick() {
        if (this.active && !this.minecraft.isWindowActive()) {
            this.cancelInteraction();
        }
        this.active = this.minecraft.isWindowActive();
        if (this.previewDirty && this.minecraft.screen == this) {
            this.updatePreview();
        }
    }

    private void updatePreview() {
        this.previewDirty = false;
        String source = this.isPreviewing() ? this.target : this.draft.match();
        ScalePreview next = ScalePreview.of(this.parent, this.draft, source);
        if (!next.equals(this.preview)) {
            this.preview = next;
            ScaleRuntime.refresh(this.minecraft);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.editingLayout) {
            this.editor.render(graphics, mouseX, mouseY, partialTick);
            return;
        }
        if (this.isPreviewing()) {
            this.renderHudExample(graphics);
            return;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        AbstractWidget.renderScrollingString(graphics, this.font, this.heading, 8, 0, this.width - 8, this.choosingTarget ? 24 : 32, 0xFFFFFF);
        if (this.profileStatus != null && this.profileButton == null) {
            int top = this.slider.getY() - 50;
            AbstractWidget.renderScrollingString(graphics, this.font, this.profileStatus, this.slider.getX(), top,
                    this.slider.getRight(), top + 20, 0xFFFFFF);
        }
        if (!this.choosingTarget && this.warning != null) {
            int top = this.hold.getBottom() + (this.parent == null ? 27 : 4);
            AbstractWidget.renderScrollingString(graphics, this.font, this.warning, 8, top, this.width - 8, top + 17, 0xFFFFA0);
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.flush();
        this.renderBlurredBackground(partialTick);
        this.renderMenuBackground(graphics);
        if (!this.choosingTarget && !this.editingLayout) {
            boolean inWorld = this.minecraft.level != null;
            renderMenuBackgroundTexture(graphics, inWorld ? INWORLD_HEADER_SEPARATOR : HEADER_SEPARATOR, 0, 30, 0, 0, this.width, 2);
            renderMenuBackgroundTexture(graphics, inWorld ? INWORLD_FOOTER_SEPARATOR : FOOTER_SEPARATOR, 0, this.height - 32, 0, 0, this.width, 2);
        }
    }

    private void renderHudExample(GuiGraphics graphics) {
        if (this.parent != null || !this.minecraft.options.hideGui) {
            return;
        }
        GuiMetrics metrics = this.preview.metrics(this.minecraft, true);
        ScaleRuntime.draw(graphics, metrics, () -> graphics.blitSprite(HOTBAR, metrics.width() / 2 - 91, metrics.height() / 2 - 10, 182, 22));
        graphics.drawCenteredString(this.font, text("example"), this.width / 2, 10, 0xFFFFFF);
    }

    private boolean shortcut(InputConstants.Key key, int modifiers) {
        if (KeyMappings.matches(KeyMappings.PREVIEW, key, modifiers)) {
            this.setPreviewKey(key);
            return true;
        }
        boolean redo = KeyMappings.matches(KeyMappings.REDO, key, modifiers);
        if (!redo && !KeyMappings.matches(KeyMappings.UNDO, key, modifiers)) {
            return false;
        }
        this.target = (redo ? this.draft.redo() : this.draft.undo()).orElse(this.target);
        this.rebuildWidgets();
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.editingLayout) {
            boolean handled = this.editor.mouseClicked(mouseX, mouseY, button);
            this.previewDirty = true;
            return handled;
        }
        InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(button);
        this.modifiers.press(key);
        if (this.isPreviewing() || this.actionKey != NO_KEY || this.isDragging()) {
            return true;
        }
        if (this.input != null) {
            if (button != InputConstants.MOUSE_BUTTON_LEFT) {
                return true;
            }
            if (this.input.isMouseOver(mouseX, mouseY)) {
                return super.mouseClicked(mouseX, mouseY, button);
            }
            this.finishInput(true);
        }
        if (this.profileButton != null && this.profileButton.active && this.profileButton.isMouseOver(mouseX, mouseY)
                && button == InputConstants.MOUSE_BUTTON_RIGHT) {
            this.previousPressed = true;
            this.setFocused(this.profileButton);
            return true;
        }
        if (!this.choosingTarget && this.slider.active && this.slider.isMouseOver(mouseX, mouseY)) {
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                this.slider.visible = false;
                this.input = this.addRenderableWidget(this.slider.input());
                this.setFocused(this.input);
                return true;
            }
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                this.draft.beginDrag(this.target);
            }
        }
        return super.mouseClicked(mouseX, mouseY, button) || this.shortcut(key, 0);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return this.editingLayout ? this.editor.mouseDragged(mouseX, mouseY, button, dragX, dragY)
                : this.isPreviewing() || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        return this.editingLayout ? this.editor.charTyped(character, modifiers) : this.isPreviewing() || super.charTyped(character, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.editingLayout) {
            return this.editor.mouseReleased(mouseX, mouseY, button);
        }
        if (this.releasePreview(InputConstants.Type.MOUSE.getOrCreate(button))) {
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && this.previousPressed) {
            this.previousPressed = false;
            if (this.getFocused() == this.profileButton && this.profileButton.isMouseOver(mouseX, mouseY)) {
                this.cycleProfile(-1);
            }
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !this.isDragging()) {
            return false;
        }
        this.draft.endDrag(true);
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private boolean releasePreview(InputConstants.Key key) {
        this.modifiers.release(key);
        if (!this.isPreviewing()) {
            return false;
        }
        if (key.equals(this.previewKey)) {
            this.setDragging(false);
            this.setPreviewKey(null);
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.editingLayout) {
            return this.editor.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (this.isPreviewing() || this.input != null || this.isDragging() || this.actionKey != NO_KEY) {
            return true;
        }
        if (!this.choosingTarget && this.slider.active && this.slider.isMouseOver(mouseX, mouseY) && scrollY != 0) {
            int step = this.modifiers.scaleStep(0);
            this.slider.step(scrollY > 0 ? step : -step);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.editingLayout) {
            boolean handled = this.editor.keyPressed(keyCode, scanCode, modifiers);
            this.previewDirty = true;
            return handled;
        }
        if (this.input != null) {
            if (keyCode == InputConstants.KEY_ESCAPE || keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
                this.finishInput(keyCode != InputConstants.KEY_ESCAPE);
            } else if (keyCode == InputConstants.KEY_TAB) {
                this.finishInput(true);
                super.keyPressed(keyCode, scanCode, modifiers);
            } else {
                this.input.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        this.modifiers.press(key);
        if (this.isPreviewing() || this.isDragging() || this.actionKey != NO_KEY) {
            if (keyCode == InputConstants.KEY_ESCAPE && this.actionKey == NO_KEY) {
                this.cancelInteraction();
            }
            return true;
        }
        if (CommonInputs.selected(keyCode) && this.getFocused() != null) {
            if (!this.choosingTarget && this.getFocused() == this.hold) {
                this.setPreviewKey(key);
            } else {
                this.actionKey = keyCode;
            }
            return true;
        }
        if (KeyMappings.matches(KeyMappings.OPEN_SCALE_SCREEN, key, modifiers)) {
            return false;
        }
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.actionKey = keyCode;
            return true;
        }
        return this.shortcut(key, modifiers) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (this.editingLayout) {
            return this.editor.keyReleased(keyCode, scanCode, modifiers);
        }
        if (this.releasePreview(InputConstants.getKey(keyCode, scanCode)) || this.input != null) {
            return true;
        }
        if (keyCode != this.actionKey || keyCode == NO_KEY) {
            return super.keyReleased(keyCode, scanCode, modifiers);
        }
        this.actionKey = NO_KEY;
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void apply() {
        if (this.minecraft.screen != this) {
            return;
        }
        if (this.scaleChanged()) {
            if (this.parent == null ? !this.saveHudDrafts(null) : !ScaleRules.save(this.draft)) {
                if (this.edit == null) {
                    this.heading = text("save_failed");
                } else {
                    this.warning = text("save_failed");
                }
                return;
            }
            if (this.draft.guiSizeChanged()) {
                this.minecraft.options.guiScale().set(this.draft.size(false));
                this.minecraft.options.save();
            }
        }
        if (this.minecraft.screen == this) {
            this.finish(true);
        }
    }

    private void finish(boolean saved) {
        if (this.edit == null) {
            this.minecraft.popGuiLayer();
            return;
        }
        String id = this.profile.id();
        if (saved && (this.scaleChanged(id) || this.edit.outer.scaleChanged(id))) {
            this.edit.outer.profilesModified(id);
        }
        this.edit.owner.home(id);
        this.minecraft.setScreen(this.edit.owner);
    }

    @Override
    public void onClose() {
        if (this.minecraft.screen != this) {
            return;
        }
        if (this.editingLayout) {
            this.editor.requestBack();
        } else if (this.input != null || this.isPreviewing()) {
            this.cancelInteraction();
        } else if (this.choosingTarget) {
            this.select(this.target);
        } else {
            this.cancel();
        }
    }

    public void cancel() {
        if (this.minecraft.screen == this && this.input == null && !this.isPreviewing() && !this.isDragging()
                && !(this.editingLayout && this.editor.editingInput())) {
            if (this.editingLayout) {
                this.editor.requestBack();
            } else {
                this.finish(false);
            }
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
