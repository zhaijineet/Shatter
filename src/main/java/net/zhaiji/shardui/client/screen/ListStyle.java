package net.zhaiji.shardui.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

final class ListStyle {
    private ListStyle() {}

    static Component counted(Component name, int matches, int total) {
        String count = matches == total ? Integer.toString(total) : matches + "/" + total;
        return name.copy().append(Component.literal(" (" + count + ")").withStyle(ChatFormatting.GRAY));
    }

    static void background(GuiGraphicsExtractor graphics, int left, int top, int right, int height,
                           boolean header, boolean hovered, boolean selected) {
        if (selected) {
            graphics.fill(left, top, right, top + height, hovered ? 0xEE414141 : 0xEE333333);
            graphics.fill(left, top, left + 2, top + height, 0xFFFFFFFF);
        } else if (header || hovered) {
            int background = header ? (hovered ? 0x38FFFFFF : 0x24FFFFFF) : 0xCC292929;
            graphics.fill(left, top, right, top + height, background);
        }
    }
}
