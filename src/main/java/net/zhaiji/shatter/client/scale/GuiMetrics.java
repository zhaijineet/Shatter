package net.zhaiji.shatter.client.scale;

public record GuiMetrics(int framebufferWidth, int framebufferHeight, double scale) {
    public GuiMetrics {
        framebufferWidth = Math.max(1, framebufferWidth);
        framebufferHeight = Math.max(1, framebufferHeight);
        if (!Double.isFinite(scale) || scale <= 0) {
            throw new IllegalArgumentException("Invalid GUI scale: " + scale);
        }
    }

    public int width() {
        return (int) Math.ceil(projectionWidth());
    }

    public int height() {
        return (int) Math.ceil(projectionHeight());
    }

    public double projectionWidth() {
        return framebufferWidth / scale;
    }

    public double projectionHeight() {
        return framebufferHeight / scale;
    }

    public static int cursor(int original, double position, double logicalSize, int windowSize) {
        if (original == Integer.MAX_VALUE || windowSize <= 0) {
            return original;
        }
        return (int) Math.floor(position * logicalSize / windowSize);
    }

    static double externalScale(double requested, double virtualScale, double nativeScale) {
        if (requested == virtualScale && requested != Math.rint(requested) && Double.isFinite(requested)) {
            return nativeScale;
        }
        return requested;
    }
}
