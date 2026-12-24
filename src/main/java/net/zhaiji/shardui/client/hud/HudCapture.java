package net.zhaiji.shardui.client.hud;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import net.zhaiji.shardui.client.scale.ScaleDraft;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HudCapture {
    public record ProfileReturn(String id, int hudSizeOverride, Map<String, ScaleDraft> drafts) {}

    private static final Session SESSION = new Session();
    private static WeakReference<ClientPacketListener> connection = new WeakReference<>(null);
    private static WeakReference<ClientLevel> level = new WeakReference<>(null);

    private HudCapture() {}

    public static void start(int seconds, String target, @Nullable ProfileReturn destination) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener current = minecraft.getConnection();
        if (minecraft.level == null || current == null || seconds < 0) {
            return;
        }
        connection = new WeakReference<>(current);
        level = new WeakReference<>(minecraft.level);
        SESSION.start(seconds, Util.getMillis(), target, destination);
    }

    @Nullable
    public static ProfileReturn profileReturn() {
        checkWorld(Minecraft.getInstance());
        return SESSION.destination;
    }

    public static void returned() {
        SESSION.destination = null;
    }

    public static void stop() {
        SESSION.active = false;
    }

    public static void clear() {
        SESSION.clearResults();
    }

    public static String takeTarget(String id) {
        return SESSION.takeTarget(id);
    }

    static boolean targets(String id) {
        return SESSION.targets(id);
    }

    public static boolean openResults() {
        boolean show = active() || SESSION.resultsPending;
        SESSION.resultsPending = false;
        return show;
    }

    public static boolean active() {
        return SESSION.active;
    }

    public static int remainingSeconds() {
        return SESSION.remainingSeconds(Util.getMillis());
    }

    public static List<String> ids() {
        return List.copyOf(SESSION.records.keySet());
    }

    @Nullable
    public static HudBox bounds(String id) {
        Entry entry = SESSION.records.get(id);
        return entry == null ? null : entry.bounds;
    }

    private static void checkWorld(Minecraft minecraft) {
        if (!SESSION.pending()) {
            return;
        }
        ClientPacketListener current = minecraft.getConnection();
        boolean connected = current != null && current == connection.get() && minecraft.level != null;
        if (!connected || level.get() != minecraft.level) {
            SESSION.leaveLevel(connected);
            level = new WeakReference<>(minecraft.level);
        }
    }

    public static void tick(Minecraft minecraft) {
        checkWorld(minecraft);
        if (active()) {
            SESSION.tick(Util.getMillis());
            if (!active() && minecraft.screen == null && !minecraft.options.hideGui) {
                minecraft.gui.setOverlayMessage(Component.translatable("shardui.hud.capture.finished", SESSION.records.size()), false);
            }
        }
    }

    static void invalidateBounds() {
        SESSION.records.values().forEach(entry -> entry.bounds = null);
    }

    static void record(String id, HudBox box) {
        SESSION.record(id, box, Util.getMillis());
    }

    public static void renderHint(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!active() || minecraft.options.hideGui || minecraft.screen != null) {
            return;
        }
        int seconds = remainingSeconds();
        int count = SESSION.records.size();
        Component hint = seconds == 0 ? Component.translatable("shardui.hud.capture.active", count)
                : Component.translatable("shardui.hud.capture.timed", seconds, count);
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(0, 0, GuiLayerManager.Z_SEPARATION * (minecraft.gui.getLayerCount() - 1) + 1);
            int top = 4;
            var debug = minecraft.getDebugOverlay();
            if (debug.showDebugScreen()) {
                boolean besideHotbar = minecraft.font.width(hint) + 8 <= graphics.guiWidth() / 2 - 92;
                boolean charts = debug.showFpsCharts() || debug.showNetworkCharts();
                top = Math.max(4, graphics.guiHeight() - (charts ? 86 : besideHotbar ? 14 : 56));
            }
            graphics.drawString(minecraft.font, hint, 4, top, 0xFFFFFFFF);
        } finally {
            graphics.pose().popPose();
        }
    }

    static final class Entry {
        HudBox bounds;
        long lastSeen;
    }

    static final class Session {
        final LinkedHashMap<String, Entry> records = new LinkedHashMap<>();
        boolean active;
        private long deadline;
        ProfileReturn destination;
        private String targetProfile;
        private String target = "";
        private boolean targetPending;
        private boolean resultsPending;

        void start(int seconds, long now, String target, @Nullable ProfileReturn destination) {
            records.clear();
            active = true;
            deadline = seconds == 0 ? 0 : now + seconds * 1000L;
            this.destination = destination;
            targetProfile = destination == null ? null : destination.id();
            this.target = target;
            targetPending = !target.isEmpty();
            resultsPending = true;
        }

        boolean pending() {
            return active || destination != null || resultsPending || targetPending || !records.isEmpty();
        }

        void leaveLevel(boolean sameConnection) {
            active = false;
            clearResults();
            if (!sameConnection) {
                destination = null;
            }
        }

        void clearResults() {
            records.clear();
            targetProfile = null;
            target = "";
            targetPending = false;
            resultsPending = false;
        }

        boolean targets(String id) {
            return active && !target.isEmpty() && target.equals(id);
        }

        String takeTarget(String id) {
            if (!targetPending || targetProfile != null && !targetProfile.equals(id) || active && !records.containsKey(target)) {
                return "";
            }
            targetPending = false;
            return target;
        }

        void tick(long now) {
            if (deadline != 0 && now >= deadline) {
                active = false;
            }
        }

        int remainingSeconds(long now) {
            return active && deadline != 0 ? (int) Math.max(0, (deadline - now + 999) / 1000) : 0;
        }

        void record(String id, HudBox box, long now) {
            if (!active) {
                return;
            }
            Entry entry = records.get(id);
            if (entry == null) {
                entry = new Entry();
            }
            entry.bounds = box;
            entry.lastSeen = now;
            records.putFirst(id, entry);
        }
    }
}
