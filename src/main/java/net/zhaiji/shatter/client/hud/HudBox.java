package net.zhaiji.shatter.client.hud;

public record HudBox(double left, double top, double right, double bottom) {
    public enum Corner {
        TOP_LEFT(-1, -1), TOP_RIGHT(1, -1), BOTTOM_LEFT(-1, 1), BOTTOM_RIGHT(1, 1);

        private final int horizontal;
        private final int vertical;

        Corner(int horizontal, int vertical) {
            this.horizontal = horizontal;
            this.vertical = vertical;
        }

        public double pivotX(HudBox box) {
            return horizontal < 0 ? box.right : box.left;
        }

        public double pivotY(HudBox box) {
            return vertical < 0 ? box.bottom : box.top;
        }

        public double factor(HudBox box, double dragX, double dragY) {
            double diagonalX = horizontal * box.width();
            double diagonalY = vertical * box.height();
            double lengthSquared = diagonalX * diagonalX + diagonalY * diagonalY;
            // 将位移投到对角线上，细长的状态条不会因鼠标在短轴上抖动而突然放大。
            return lengthSquared == 0 ? 1 : 1 + (dragX * diagonalX + dragY * diagonalY) / lengthSquared;
        }
    }

    public double width() {
        return right - left;
    }

    public double height() {
        return bottom - top;
    }

    public double centerX() {
        return (left + right) * 0.5;
    }

    public double centerY() {
        return (top + bottom) * 0.5;
    }

    public HudBox union(HudBox other) {
        return new HudBox(Math.min(left, other.left), Math.min(top, other.top),
                Math.max(right, other.right), Math.max(bottom, other.bottom));
    }

    public boolean intersects(HudBox other) {
        return left <= other.right && top <= other.bottom && right >= other.left && bottom >= other.top;
    }

    public boolean contains(double horizontal, double vertical, double margin) {
        return horizontal >= left - margin && horizontal <= right + margin && vertical >= top - margin && vertical <= bottom + margin;
    }

    public HudBox move(double horizontal, double vertical) {
        return new HudBox(left + horizontal, top + vertical, right + horizontal, bottom + vertical);
    }

    public HudBox transform(HudTransform transform) {
        return new HudBox(transform.horizontal(left), transform.vertical(top), transform.horizontal(right), transform.vertical(bottom));
    }
}
