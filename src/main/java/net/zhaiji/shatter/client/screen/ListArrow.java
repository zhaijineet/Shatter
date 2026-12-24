package net.zhaiji.shatter.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.zhaiji.shatter.Shatter;

final class ListArrow {
    private static final Identifier RIGHT = Identifier.fromNamespaceAndPath(Shatter.MOD_ID, "arrow_right");
    private static final Identifier DOWN = Identifier.fromNamespaceAndPath(Shatter.MOD_ID, "arrow_down");
    private static final int SIZE = 8;
    static final int COLUMN_WIDTH = SIZE + 4;

    private ListArrow() {}

    static void draw(GuiGraphicsExtractor graphics, int left, int top, int height, boolean expanded) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, expanded ? DOWN : RIGHT, left, top + (height - SIZE) / 2, SIZE, SIZE);
    }
}
