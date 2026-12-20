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
        return previous != null ? previous : history;
    }

    boolean trusted() {
        return trusted;
    }

    void measured(HudBox box) {
        live = box;
        history = box;
        preview = null;
    }

    HudBox source() {
        if (live != null && !trusted) {
            return live;
        }
        return provided != null ? provided : history;
    }

    HudBox previewSource() {
        return provided != null || preview == null ? source() : preview;
    }

    void preview(HudBox sample) {
        preview = sample;
    }

    Origin origin() {
        if (live != null) return Origin.LIVE;
        if (preview != null) return Origin.PREVIEW;
        if (provided != null) return Origin.PROVIDED;
        return history == null ? Origin.UNKNOWN : Origin.HISTORY;
    }
}
