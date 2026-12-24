package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.zhaiji.shatter.client.hud.HudOpacity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
    @Shadow @Final private List<?> meshesToDraw;
    @Unique private final List<Integer> shatter$copies = new ArrayList<>();
    @Unique private final List<HudOpacity> shatter$regions = new ArrayList<>();

    @Inject(method = "addElementToMesh", at = @At("TAIL"))
    private void shatter$splitLayer(GuiElementRenderState element, CallbackInfo callback) {
        if (element instanceof HudOpacity marker && marker.start()) {
            shatter$regions.add(marker);
            shatter$copies.add(meshesToDraw.size());
        }
    }

    @WrapMethod(method = "executeDrawRange")
    private void shatter$drawLayers(Supplier<String> label, RenderTarget target, GpuBufferSlice fog, GpuBufferSlice transforms,
                                    GpuBuffer indices, VertexFormat.IndexType indexType, int start, int end, Operation<Void> original) {
        // 复制纹理不能处于打开的RenderPass中，保留原版模糊前后的批次边界。
        int cursor = start;
        for (int index = 0; index < shatter$copies.size(); index++) {
            int split = shatter$copies.get(index);
            if (split >= start && split < end) {
                if (cursor < split) {
                    original.call(label, target, fog, transforms, indices, indexType, cursor, split);
                }
                shatter$regions.get(index).copy(target);
                cursor = split;
            }
        }
        original.call(label, target, fog, transforms, indices, indexType, cursor, end);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void shatter$finishFrame(CallbackInfo callback) {
        if (shatter$copies.isEmpty()) {
            HudOpacity.release();
        } else {
            shatter$copies.clear();
            shatter$regions.clear();
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void shatter$release(CallbackInfo callback) {
        HudOpacity.release();
    }
}
