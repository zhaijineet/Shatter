package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.zhaiji.shardui.client.hud.HudOpacity;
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
    @Unique private final List<Integer> shardui$copies = new ArrayList<>();
    @Unique private final List<HudOpacity> shardui$regions = new ArrayList<>();

    @Inject(method = "addElementToMesh", at = @At("TAIL"))
    private void shardui$splitLayer(GuiElementRenderState element, CallbackInfo callback) {
        if (element instanceof HudOpacity marker && marker.start()) {
            shardui$regions.add(marker);
            shardui$copies.add(meshesToDraw.size());
        }
    }

    @WrapMethod(method = "executeDrawRange")
    private void shardui$drawLayers(Supplier<String> label, RenderTarget target, GpuBufferSlice fog, GpuBufferSlice transforms,
                                    GpuBuffer indices, VertexFormat.IndexType indexType, int start, int end, Operation<Void> original) {
        // 复制纹理不能处于打开的RenderPass中，保留原版模糊前后的批次边界。
        int cursor = start;
        for (int index = 0; index < shardui$copies.size(); index++) {
            int split = shardui$copies.get(index);
            if (split >= start && split < end) {
                if (cursor < split) {
                    original.call(label, target, fog, transforms, indices, indexType, cursor, split);
                }
                shardui$regions.get(index).copy(target);
                cursor = split;
            }
        }
        original.call(label, target, fog, transforms, indices, indexType, cursor, end);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void shardui$finishFrame(CallbackInfo callback) {
        if (shardui$copies.isEmpty()) {
            HudOpacity.release();
        } else {
            shardui$copies.clear();
            shardui$regions.clear();
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void shardui$release(CallbackInfo callback) {
        HudOpacity.release();
    }
}
