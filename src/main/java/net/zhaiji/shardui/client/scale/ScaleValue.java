package net.zhaiji.shardui.client.scale;

record ScaleValue(Double multiplier) {
    static final ScaleValue GLOBAL = new ScaleValue(null);

    ScaleValue {
        if (multiplier != null && !RuleSet.validMultiplier(multiplier)) {
            throw new IllegalArgumentException("Invalid scale: " + multiplier);
        }
    }

    boolean global() {
        return multiplier == null;
    }

    String serialized() {
        return global() ? "global" : multiplier.toString();
    }
}
