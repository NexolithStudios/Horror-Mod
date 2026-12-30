package com.nexolith.leftthegame.fake;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Turns their head like a hand on a mouse does: fast, a bit too far, then back */
public final class Eyes {

  private final FakePlayer me;
  private float yaw, pitch, spin, tilt;

  Eyes(FakePlayer me) {
    this.me = me;
  }

  public void at(Vec3 spot) {
    Vec3 to = spot.subtract(me.getEyePosition());
    yaw = (float) Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG;
    pitch = (float) -Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG;
  }

  /** Somewhere else for a change */
  public void around() {
    yaw += me.getRandom().nextInt(-100, 100);
    pitch = me.getRandom().nextInt(-15, 30);
  }

  /** Close enough to click on it */
  public boolean there() {
    return Math.abs(left()) < 8 && Math.abs(pitch - me.getXRot()) < 8;
  }

  void tick() {
    spin = spin * 0.55F + Mth.clamp(left(), -90, 90) * 0.18F;
    tilt = tilt * 0.55F + (pitch - me.getXRot()) * 0.18F;
    me.setYRot(me.getYRot() + spin);
    me.setXRot(Mth.clamp(me.getXRot() + tilt, -90, 90));
  }

  private float left() {
    return Mth.wrapDegrees(yaw - me.getYRot());
  }
}
