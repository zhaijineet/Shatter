package net.zhaiji.shatter.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.zhaiji.shatter.Shatter;

final class ListArrow {
    private static final ResourceLocation RIGHT = ResourceLocation.fromNamespaceAndPath(Shatter.MOD_ID, "arrow_right");
    private static final ResourceLocation DOWN = ResourceLocation.fromNamespaceAndPath(Shatter.MOD_ID, "arrow_down");
    private static final int SIZE = 8;
    static final int COLUMN_WIDTH = SIZE + 4;

    private ListArrow() {}

    static void draw(GuiGraphics graphics, int left, int top, int height, boolean expanded) {
        graphics.blitSprite(expanded ? DOWN : RIGHT, left, top + (height - SIZE) / 2, SIZE, SIZE);
    }
}
