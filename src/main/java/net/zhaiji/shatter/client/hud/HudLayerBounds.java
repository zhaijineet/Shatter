package net.zhaiji.shatter.client.hud;

import net.zhaiji.shatter.client.hud.HudLayers.Origin;

/**
 * 分开保留实际绘制、预设和仅编辑期间可用的预览范围。
 */
final class HudLayerBounds {
    private final HudBox preset;
    private HudBox history;
    private HudBox provided;
    private HudBox live;
    private HudBox raw;
    private HudBox preview;
    private boolean trusted;

    HudLayerBounds(HudBox preset) {
        this.preset = preset;
        this.provided = preset;
    }

    HudBox prepare(HudBox authoritative, HudBox fallback) {
        boolean useMeasurement = !trusted && authoritative == null && live != null;
        trusted = authoritative != null;
        provided = trusted ? authoritative : fallback != null ? fallback : preset;
        HudBox previous = useMeasurement ? live : provided;
        live = null;
        raw = null;
        return previous != null ? previous : history;
    }

    boolean trusted() {
        return trusted;
    }

    void measured(HudBox box) {
        live = live == null ? box : live.union(box);
        history = live;
        preview = null;
    }

    HudBox live() {
        return live;
    }

    HudBox capture(HudBox box) {
        raw = raw == null ? box : raw.union(box);
        return raw;
    }

    static boolean onScreen(double left, double top, double right, double bottom, int width, int height) {
        return left < width && top < height && right > 0 && bottom > 0;
    }

    boolean previewing() {
        return preview != null;
    }

    HudBox source() {
        if (live != null && !trusted) {
            return live;
        }
        return provided != null ? provided : history;
    }

    HudBox projectionAnchor() {
        // 跨倍率只对齐原生排版的位移，不让文案长度、气泡数等实时内容带动坐标。
        return provided != null ? provided : source();
    }

    HudBox previewSource() {
        return provided != null || preview == null ? source() : preview;
    }

    void preview(HudBox sample) {
        preview = sample;
    }

    Origin origin() {
        if (trusted) return Origin.PROVIDED;
        if (live != null) return Origin.LIVE;
        if (provided != null) return provided == preset ? Origin.PRESET : Origin.FALLBACK;
        if (preview != null) return Origin.PREVIEW;
        return history == null ? Origin.UNKNOWN : Origin.HISTORY;
    }
}
