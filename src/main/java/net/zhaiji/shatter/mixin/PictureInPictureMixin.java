package net.zhaiji.shatter.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.GuiBannerResultRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiBookModelRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiProfilerChartRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiSignRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiSkinRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.zhaiji.shatter.client.hud.HudMeasurement;
import net.zhaiji.shatter.client.scale.ScaleRuntime;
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
    private Matrix3x2f shatter$projection;
    @Unique
    private ScreenRectangle shatter$bounds;

    // 这些画中画状态原本不保存提取矩阵；裁剪区已变换，必须先变换边界再求交。
    @Inject(method = "<init>", at = @At("RETURN"))
    private void shatter$captureProjection(CallbackInfo callback) {
        if (shatter$projection != null) {
            return;
        }
        shatter$projection = HudMeasurement.picturePose();
        if (shatter$projection == null) {
            float scale = ScaleRuntime.projectionScale();
            if (scale == 1.0F) {
                return;
            }
            shatter$projection = new Matrix3x2f().scaling(scale);
        }
        ScreenRectangle bounds = new ScreenRectangle(x0(), y0(), x1() - x0(), y1() - y0()).transformMaxBounds(shatter$projection);
        ScreenRectangle scissor = scissorArea();
        shatter$bounds = scissor == null ? bounds : scissor.intersection(bounds);
    }

    @Override
    public Matrix3x2f pose() {
        return shatter$projection == null ? IDENTITY_POSE : shatter$projection;
    }

    @ModifyReturnValue(method = "bounds()Lnet/minecraft/client/gui/navigation/ScreenRectangle;", at = @At("RETURN"))
    private ScreenRectangle shatter$bounds(ScreenRectangle original) {
        return shatter$projection == null ? original : shatter$bounds;
    }
}
