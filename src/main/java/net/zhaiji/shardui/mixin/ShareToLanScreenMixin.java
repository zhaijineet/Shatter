package net.zhaiji.shardui.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.world.level.GameType;
import net.zhaiji.shardui.client.scale.ScreenInput;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ShareToLanScreen.class)
public abstract class ShareToLanScreenMixin {
    @Shadow @Nullable private EditBox portEdit;

    // 原版按钮直接读取这两个字段构造，预览重建时不再用世界默认值覆盖玩家的选择。
    @WrapWithCondition(method = "init()V", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/client/gui/screens/ShareToLanScreen;gameMode:Lnet/minecraft/world/level/GameType;"))
    private boolean shardui$initializeGameMode(ShareToLanScreen screen, GameType gameMode) {
        return !ScreenInput.preservingLanSettings(screen);
    }

    @WrapWithCondition(method = "init()V", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/client/gui/screens/ShareToLanScreen;commands:Z"))
    private boolean shardui$initializeCommands(ShareToLanScreen screen, boolean commands) {
        return !ScreenInput.preservingLanSettings(screen);
    }

    @WrapMethod(method = "init()V")
    private void shardui$preservePort(Operation<Void> original) {
        EditBox previous = this.portEdit;
        original.call();
        if (previous != null && previous.getClass() == EditBox.class && this.portEdit != null && this.portEdit != previous
                && this.portEdit.getClass() == EditBox.class && this.portEdit.getValue().isEmpty() && !previous.getValue().isEmpty()
                && ScreenInput.preservingLanSettings((ShareToLanScreen) (Object) this)) {
            // 由新输入框的原版响应器同步校验、提示和开始按钮；空值沿用已有的自动端口。
            this.portEdit.setValue(previous.getValue());
        }
    }
}
