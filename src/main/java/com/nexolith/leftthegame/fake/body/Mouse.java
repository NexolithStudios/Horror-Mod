package com.nexolith.leftthegame.fake.body;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Turns the view like a hand does: one quick swing that lands a little off,
 * then small corrections
 */
public final class Mouse {

  private final Body body;
  private final RandomSource random;

  private float yaw;
  private float pitch;
  private float slack = 5;

  private float fromYaw;
  private float fromPitch;
  private float byYaw;
  private float byPitch;
  private int tick;
  private int length;
  private int rest;
  /** Someone looks at something on purpose, not just where they walk */
  private boolean taken;

  Mouse(Body body) {
    this.body = body;
    random = body.getRandom();
  }

  /** Forgets everything after a jump to somewhere else */
  void reset() {
    yaw = body.getYRot();
    pitch = body.getXRot();
    tick = length = rest = 0;
  }

  public boolean taken() {
    return taken;
  }

  /** Slack is how many degrees off is still good enough */
  public void turn(float yaw, float pitch, float slack) {
    taken = true;
    follow(yaw, pitch, slack);
  }

  /** Only what walking needs, anything else goes first */
  public void follow(float yaw, float pitch, float slack) {
    float moved = Mth.wrapDegrees(yaw - this.yaw);
    float raised = pitch - this.pitch;
    this.yaw = yaw;
    this.pitch = Mth.clamp(pitch, -90, 90);
    this.slack = slack;
    // Follows what moves away in the middle of a swing
    if (tick < length && Math.abs(moved) < 20 && Math.abs(raised) < 20) {
      byYaw += moved;
      byPitch += raised;
    } else if (Math.abs(moved) >= 20) {
      length = tick;
      rest = Math.min(rest, 1);
    }
  }

  public void at(Vec3 point, float slack) {
    Vec3 way = point.subtract(body.getEyePosition());
    double flat = way.horizontalDistance();
    // Straight up or down has no direction, keep the one we have
    float yaw = flat < 1.0E-3 ? body.getYRot() : yawOf(way);
    turn(yaw, (float) -Math.toDegrees(Math.atan2(way.y, flat)), slack);
  }

  /** People look at faces */
  public void at(Entity entity, float slack) {
    at(entity.getEyePosition().subtract(0, 0.1, 0), slack);
  }

  public static float yawOf(Vec3 way) {
    return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
  }

  /** How far the view still is from where it should be */
  public float off() {
    return length(
      Mth.wrapDegrees(yaw - body.getYRot()),
      pitch - body.getXRot()
    );
  }

  public boolean settled() {
    return tick >= length && off() <= slack;
  }

  void tick() {
    taken = false;
    if (tick < length) {
      tick++;
      float t = (float) tick / length;
      // Starts and ends softly, fastest in the middle
      float done = t * t * t * (10 + t * (6 * t - 15));
      body.setYRot(fromYaw + byYaw * done);
      body.setXRot(Mth.clamp(fromPitch + byPitch * done, -90, 90));
      if (tick == length) rest = 1 + random.nextInt(3);
    } else if (rest > 0) {
      rest--;
    } else if (off() > slack) {
      swing();
    }
  }

  private void swing() {
    fromYaw = body.getYRot();
    fromPitch = body.getXRot();
    byYaw = Mth.wrapDegrees(yaw - fromYaw);
    byPitch = pitch - fromPitch;
    float far = length(byYaw, byPitch);
    float seconds = 0.08F + 0.3F * Mth.sqrt(far / 90);
    if (!body.keys.walking()) seconds *= 0.7F;
    seconds *= body.habits.turning();
    length = Math.max(1, Math.round(seconds * 20));
    tick = 0;
    // Big swings miss by a few percent, mostly a little short
    float miss = far < 10 ? 0 : 0.09F * random.nextFloat() - 0.06F;
    byYaw *= 1 + miss;
    byPitch *= 1 + miss * (random.nextFloat() - 0.3F);
    byPitch += Math.min(far / 40, 1.5F) * (random.nextFloat() - 0.5F);
  }

  private static float length(float a, float b) {
    return Mth.sqrt(a * a + b * b);
  }
}
