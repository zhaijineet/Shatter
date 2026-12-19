package net.zhaiji.shatter.client.hud;

import java.util.List;

public final class HudSnap {
    private record Match(int edge, double line) {
        double adjustment(double[] moving) {
            return line - moving[edge];
        }
    }

    private Match horizontal;
    private Match vertical;

    public void clear() {
        horizontal = null;
        vertical = null;
    }

    public double guideX() {
        return horizontal == null ? Double.NaN : horizontal.line();
    }

    public double guideY() {
        return vertical == null ? Double.NaN : vertical.line();
    }

    public HudBox align(HudBox moving, List<HudBox> targets, double unitsPerPixel) {
        double[] columns = {moving.left(), moving.centerX(), moving.right()};
        double[] rows = {moving.top(), moving.centerY(), moving.bottom()};
        horizontal = closest(horizontal, columns, targets, unitsPerPixel, true);
        vertical = closest(vertical, rows, targets, unitsPerPixel, false);
        return moving.move(horizontal == null ? 0 : horizontal.adjustment(columns), vertical == null ? 0 : vertical.adjustment(rows));
    }

    private static Match closest(Match previous, double[] moving, List<HudBox> targets, double unitsPerPixel, boolean horizontal) {
        if (previous != null && Math.abs(previous.adjustment(moving)) <= 7 * unitsPerPixel) {
            return previous;
        }
        Match best = null;
        double distance = 4 * unitsPerPixel;
        for (HudBox target : targets) {
            double[] lines = horizontal ? new double[]{target.left(), target.centerX(), target.right()}
                    : new double[]{target.top(), target.centerY(), target.bottom()};
            for (int edge = 0; edge < 3; edge++) {
                for (int line = 0; line < 3; line++) {
                    if ((edge == 1) != (line == 1)) {
                        continue;
                    }
                    double difference = Math.abs(lines[line] - moving[edge]);
                    if (difference < distance || best == null && difference == distance) {
                        distance = difference;
                        best = new Match(edge, lines[line]);
                    }
                }
            }
        }
        return best;
    }
}
