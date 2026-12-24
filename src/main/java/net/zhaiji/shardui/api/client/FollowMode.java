package net.zhaiji.shardui.api.client;

public enum FollowMode {
    /**
     * 以目标中心为原点定位，保留独立缩放和显隐。
     */
    POSITION,
    /**
     * 共享目标的空间变换、隐藏和锁定，不改变图层自身的原生绘制位置。
     */
    FULL
}
