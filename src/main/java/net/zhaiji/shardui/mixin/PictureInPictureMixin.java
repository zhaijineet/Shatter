package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.GuiBannerResultRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiBookModelRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiProfilerChartRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiSignRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiSkinRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.zhaiji.shardui.client.hud.HudMeasurement;
import net.zhaiji.shardui.client.scale.ScaleRuntime;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({GuiEntityRenderState.class, GuiSkinRenderState.class, GuiBookModelRenderState.class,
        GuiBannerResultRenderState.class, GuiSignRenderState.class, GuiProfilerChartRenderState.class})
public abstract class PictureInPictureMixin implements PictureInPictureRenderState {
    @Unique
    private Matrix3x2f shardui$projection;
    @Unique
    private ScreenRectangle shardui$bounds;

    // 这些画中画状态原本不保存提取矩阵；裁剪区已变换，必须先变换边界再求交。
    @Inject(method = "<init>", at = @At("RETURN"))
    private void shardui$captureProjection(CallbackInfo callback) {
        if (shardui$projection != null) {
            return;
        }
        shardui$projection = HudMeasurement.picturePose();
        if (shardui$projection == null) {
            float scale = ScaleRuntime.projectionScale();
            if (scale == 1.0F) {
                return;
            }
            shardui$projection = new Matrix3x2f().scaling(scale);
        }
        ScreenRectangle bounds = new ScreenRectangle(x0(), y0(), x1() - x0(), y1() - y0()).transformMaxBounds(shardui$projection);
        ScreenRectangle scissor = scissorArea();
        shardui$bounds = scissor == null ? bounds : scissor.intersection(bounds);
    }

    @Override
    public Matrix3x2f pose() {
        return shardui$projection == null ? IDENTITY_POSE : shardui$projection;
    }

    @ModifyReturnValue(method = "bounds()Lnet/minecraft/client/gui/navigation/ScreenRectangle;", at = @At("RETURN"))
    private ScreenRectangle shardui$bounds(ScreenRectangle original) {
        return shardui$projection == null ? original : shardui$bounds;
    }
}
