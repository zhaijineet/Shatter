package net.zhaiji.shatter.client.hud;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import net.zhaiji.shatter.client.scale.ScaleDraft;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HudCapture {
    public record ProfileReturn(String id, int hudSize, Map<String, ScaleDraft> drafts) {}

    private static final Session SESSION = new Session();
    private static ProfileReturn profileReturn;
    private static String targetProfile;
    private static boolean resultsPending;
    private static String pendingTarget = "";
    private static WeakReference<ClientLevel> level = new WeakReference<>(null);

    private HudCapture() {}

    public static void start(int seconds, String target, @Nullable ProfileReturn destination) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null || seconds < 0) {
            return;
        }
        level = new WeakReference<>(current);
        SESSION.start(seconds, Util.getMillis());
        profileReturn = destination;
        targetProfile = destination == null ? null : destination.id();
        pendingTarget = target;
        resultsPending = true;
    }

    @Nullable
    public static ProfileReturn profileReturn() {
        return level.get() == Minecraft.getInstance().level ? profileReturn : null;
    }

    public static void returned() {
        profileReturn = null;
    }

    public static void stop() {
        SESSION.active = false;
    }

    public static void clear() {
        SESSION.records.clear();
        profileReturn = null;
        targetProfile = null;
        pendingTarget = "";
        resultsPending = false;
    }

    public static String takeTarget(String id) {
        if (targetProfile != null && !targetProfile.equals(id) || active() && !SESSION.records.containsKey(pendingTarget)) {
            return "";
        }
        String target = pendingTarget;
        pendingTarget = "";
        return target;
    }

    public static boolean openResults() {
        boolean show = active() || resultsPending;
        resultsPending = false;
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

    public static void tick(Minecraft minecraft) {
        if (!active() && !resultsPending && SESSION.records.isEmpty()) {
            return;
        }
        if (minecraft.level == null || level.get() != minecraft.level) {
            stop();
            clear();
        } else if (active()) {
            SESSION.tick(Util.getMillis());
            if (!active() && minecraft.screen == null && !minecraft.options.hideGui) {
                minecraft.gui.setOverlayMessage(Component.translatable("shatter.hud.capture.finished", SESSION.records.size()), false);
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
        Component hint = seconds == 0 ? Component.translatable("shatter.hud.capture.active", count)
                : Component.translatable("shatter.hud.capture.timed", seconds, count);
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(0, 0, GuiLayerManager.Z_SEPARATION * (minecraft.gui.getLayerCount() - 1) + 1);
            graphics.drawString(minecraft.font, hint, 4, 4, 0xFFFFFFFF);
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

        void start(int seconds, long now) {
            records.clear();
            active = true;
            deadline = seconds == 0 ? 0 : now + seconds * 1000L;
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
