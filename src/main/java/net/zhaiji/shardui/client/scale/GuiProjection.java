package net.zhaiji.shardui.client.scale;

import net.minecraft.client.gui.GuiGraphicsExtractor;

final class GuiProjection {
    private GuiProjection() {}

    static void draw(GuiGraphicsExtractor graphics, float previous, float target, Runnable action) {
        if (previous == target) {
            action.run();
            return;
        }
        // 延迟提交时渲染器只使用原版整数倍率，提取时把差值左乘到每个元素保存的矩阵。
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            float ratio = target / previous;
            pose.scaleLocal(ratio, ratio);
            action.run();
        } finally {
            pose.popMatrix();
        }
    }
}
