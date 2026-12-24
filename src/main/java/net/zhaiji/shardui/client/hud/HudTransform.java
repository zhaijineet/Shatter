package net.zhaiji.shardui.client.hud;

public record HudTransform(double scale, double offsetX, double offsetY) {
    public static final HudTransform IDENTITY = new HudTransform(1, 0, 0);

    public boolean identity() {
        return scale == 1 && offsetX == 0 && offsetY == 0;
    }

    public double horizontal(double value) {
        return value * scale + offsetX;
    }

    public double vertical(double value) {
        return value * scale + offsetY;
    }
}
