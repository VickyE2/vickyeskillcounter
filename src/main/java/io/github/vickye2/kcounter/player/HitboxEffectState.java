package io.github.vickye2.kcounter.player;

public class HitboxEffectState {

    private int burningTicks;
    private int freezingTicks;

    public void ignite(int duration) {
        burningTicks = Math.max(burningTicks, duration);
    }

    public void freeze(int duration) {
        freezingTicks = Math.max(freezingTicks, duration);
    }

    public boolean isBurning() {
        return burningTicks > 0;
    }

    public boolean isFrozen() {
        return freezingTicks > 0;
    }

    public void tick() {
        if (burningTicks > 0) burningTicks--;
        if (freezingTicks > 0) freezingTicks--;
    }
}