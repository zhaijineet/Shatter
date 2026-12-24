package net.zhaiji.shardui.api.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.zhaiji.shardui.client.hud.HudLayers;

public final class HudElements {
    private HudElements() {}

    /**
     * 在已声明的容器图层内同步绘制子元素；上下文不匹配时仍原样执行绘制，不附加布局变换。
     * 使用容器收到的同一个GuiGraphicsExtractor，不要嵌套子元素；绘制异常会原样向调用方传播。
     */
    public static void render(Identifier element, GuiGraphicsExtractor graphics, Runnable renderer) {
        HudLayers.renderElement(element, graphics, renderer);
    }
}
