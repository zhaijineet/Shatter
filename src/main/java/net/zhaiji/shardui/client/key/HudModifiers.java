package net.zhaiji.shardui.client.key;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.settings.KeyModifier;

import java.util.HashSet;
import java.util.Set;

public final class HudModifiers {
    // 屏幕会消费按键事件，不能依赖游戏内KeyMapping的按下状态。
    private final Set<InputConstants.Key> pressed = new HashSet<>();

    public void press(InputConstants.Key key) {
        pressed.add(key);
    }

    public void release(InputConstants.Key key) {
        pressed.remove(key);
    }

    public void clear() {
        pressed.clear();
    }

    public boolean multiSelect() {
        return held(KeyMappings.HUD_MULTI_SELECT, 0);
    }

    public boolean lock() {
        return held(KeyMappings.HUD_LOCK, 0);
    }

    public boolean bypassSnap() {
        return held(KeyMappings.HUD_BYPASS_SNAP, 0);
    }

    public int scaleStep(int modifiers) {
        return held(KeyMappings.COARSE_STEP, modifiers) ? 5 : 1;
    }

    public int moveStep(int modifiers) {
        return held(KeyMappings.COARSE_STEP, modifiers) ? 10 : 1;
    }

    private boolean held(KeyMapping mapping, int modifiers) {
        if (mapping.isUnbound() || !mapping.getKeyConflictContext().isActive()) {
            return false;
        }
        KeyModifier modifier = mapping.getKeyModifier();
        if (modifier != KeyModifier.NONE && !active(modifier, modifiers)) {
            return false;
        }
        if (mapping == KeyMappings.COARSE_STEP && mapping.isDefault()) {
            return active(KeyModifier.SHIFT, modifiers);
        }
        return down(mapping.getKey()) || down(KeyMappings.rightKey(mapping));
    }

    private boolean active(KeyModifier modifier, int modifiers) {
        for (InputConstants.Key key : modifier.codes()) {
            if (pressed.contains(key)) {
                return true;
            }
        }
        return KeyMappings.active(modifier, modifiers);
    }

    private boolean down(InputConstants.Key key) {
        return key != InputConstants.UNKNOWN && (pressed.contains(key) || key.getType() == InputConstants.Type.KEYSYM
                && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key.getValue()));
    }
}
