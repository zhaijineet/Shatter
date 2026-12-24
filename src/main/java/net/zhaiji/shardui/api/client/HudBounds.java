package net.zhaiji.shardui.api.client;

/**
 * 原始HUD逻辑坐标中的矩形，左上角为原点，宽高必须为正数。
 */
public record HudBounds(double x, double y, double width, double height) {
    public static HudBounds of(double x, double y, double width, double height) {
        return new HudBounds(x, y, width, height);
    }
}
