package net.zhaiji.shatter.client.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class HudPlacement {
    public record Position(int left, int top) {}

    private static final int HANDLE_MARGIN = 6;
    private static final int MOVE_GAP = 4;
    private Position previous;

    public void clear() {
        previous = null;
    }

    /**
     * 在屏幕UI坐标下放置工具栏，选中项和手柄中心点框优先于其他可见HUD。
     */
    public Position place(int screenWidth, int screenHeight, int panelWidth, int panelHeight,
                          List<HudBox> selected, List<HudBox> visible) {
        int maxLeft = Math.max(0, screenWidth - panelWidth);
        int maxTop = Math.max(0, screenHeight - panelHeight);
        Position preferred = previous == null ? new Position(maxLeft / 2, Math.min(6, maxTop / 2))
                : new Position(Math.min(previous.left, maxLeft), Math.min(previous.top, maxTop));
        Search search = new Search(panelWidth, panelHeight, maxLeft, maxTop, preferred);
        if (search.free(selected, HANDLE_MARGIN) && search.free(visible, 0)) {
            previous = preferred;
        } else {
            // 移动后多留一点空隙，后续几帧的小幅变化无需再次移动。
            Position roomy = search.best(selected, visible, MOVE_GAP, false);
            previous = roomy != null ? roomy : search.best(selected, visible, 0, previous != null);
        }
        return previous;
    }

    private record Edge(int column, int top, int bottom, int direction, boolean selected) {
        Edge(int column) {
            this(column, 0, 0, 0, false);
        }
    }

    private record Search(int width, int height, int maxLeft, int maxTop, Position preferred) {
        boolean free(List<HudBox> boxes, int margin) {
            for (HudBox box : boxes) {
                if (box.left() - margin < preferred.left + width && box.right() + margin > preferred.left
                        && box.top() - margin < preferred.top + height && box.bottom() + margin > preferred.top) {
                    return false;
                }
            }
            return true;
        }

        private void contacts(List<Edge> edges, Set<Integer> rows, List<HudBox> boxes, int margin, boolean selected) {
            for (HudBox box : boxes) {
                int left = (int) Math.max(0, Math.floor(box.left()) - margin);
                int right = (int) Math.min(maxLeft + width, Math.ceil(box.right()) + margin);
                int top = (int) Math.max(0, Math.floor(box.top()) - margin);
                int bottom = (int) Math.min(maxTop + height, Math.ceil(box.bottom()) + margin);
                if (left >= right || top >= bottom) {
                    continue;
                }
                rows.add(Math.max(0, top - height));
                rows.add(Math.min(maxTop, bottom));
                // 工具栏的右边进入/离开障碍、左边进入/离开障碍时，重叠宽度的斜率才会变化。
                edges.add(new Edge(left - width, top, bottom, 1, selected));
                edges.add(new Edge(right - width, top, bottom, -1, selected));
                edges.add(new Edge(left, top, bottom, -1, selected));
                edges.add(new Edge(right, top, bottom, 1, selected));
            }
        }

        Position best(List<HudBox> selected, List<HudBox> visible, int gap, boolean keepPrevious) {
            List<Edge> edges = new ArrayList<>(List.of(new Edge(0), new Edge(preferred.left), new Edge(maxLeft)));
            Set<Integer> rows = new TreeSet<>(List.of(0, preferred.top, maxTop));
            contacts(edges, rows, selected, HANDLE_MARGIN + gap, true);
            contacts(edges, rows, visible, gap, false);
            edges.sort(Comparator.comparingInt(Edge::column));

            Position best = null;
            long bestSelected = Long.MAX_VALUE;
            long bestVisible = Long.MAX_VALUE;
            long bestDistance = Long.MAX_VALUE;
            long previousSelected = 0, previousVisible = 0;
            for (int top : rows) {
                long selectedArea = 0, visibleArea = 0;
                long selectedSlope = 0, visibleSlope = 0;
                int start = edges.getFirst().column;
                for (Edge edge : edges) {
                    int left = edge.column;
                    if (left > maxLeft) {
                        break;
                    }
                    selectedArea += selectedSlope * (left - start);
                    visibleArea += visibleSlope * (left - start);
                    start = left;
                    int overlap = Math.max(0, Math.min(top + height, edge.bottom) - Math.max(top, edge.top));
                    if (edge.selected) {
                        selectedSlope += edge.direction * overlap;
                    } else {
                        visibleSlope += edge.direction * overlap;
                    }
                    if (left < 0 || gap > 0 && (selectedArea != 0 || visibleArea != 0)) {
                        continue;
                    }
                    long distance = (long) Math.abs(left - preferred.left) + Math.abs(top - preferred.top);
                    if (distance == 0) {
                        previousSelected = selectedArea;
                        previousVisible = visibleArea;
                    }
                    if (selectedArea < bestSelected || selectedArea == bestSelected && (visibleArea < bestVisible
                            || visibleArea == bestVisible && distance < bestDistance)) {
                        best = new Position(left, top);
                        bestSelected = selectedArea;
                        bestVisible = visibleArea;
                        bestDistance = distance;
                    }
                }
            }
            return keepPrevious && similar(previousSelected, bestSelected) && similar(previousVisible, bestVisible)
                    ? preferred : best;
        }

        private boolean similar(long current, long best) {
            // 拥挤时忽略一条像素的面积差，但绝不放弃能完全避开的机会。
            return current <= best || best > 0 && current - best <= Math.min(width, height);
        }
    }
}
