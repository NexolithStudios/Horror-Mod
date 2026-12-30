package com.nexolith.leftthegame.fake.job;

import com.nexolith.leftthegame.fake.FakePlayer;
import com.nexolith.leftthegame.fake.Land;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Comes over and hangs out for a while, like people do when they wait for you */
public final class Visit {

  private final FakePlayer me;
  private final ServerPlayer friend;
  private final int end;
  private int sneaks, next, glance;
  private boolean close;
  private Vec3 spot;

  public Visit(FakePlayer me, ServerPlayer friend, int time) {
    this.me = me;
    this.friend = friend;
    end = me.tickCount + time;
  }

  public boolean tick() {
    if (
      friend.isRemoved() || friend.level() != me.level() || me.tickCount > end
    ) return false;
    double away = me.distanceTo(friend);
    close = away < (close ? 7 : 4);
    if (!close) {
      me.setShiftKeyDown(false);
      boolean coming = me.walk.to(friend.position(), 3);
      if (
        away < 10 && !me.hands.busy() && me.hasLineOfSight(friend)
      ) me.eyes.at(friend.getEyePosition());
      return coming || away < 16;
    }
    if (spot != null && me.walk.to(spot, 1.5)) return true;
    spot = null;
    if (--glance < 0) me.eyes.at(friend.getEyePosition());
    // Crouching is how everyone says hi
    if (friend.isCrouching() && sneaks == 0) sneaks = 24;
    if (sneaks > 0) sneaks--;
    me.setShiftKeyDown((sneaks / 3) % 2 == 1);
    if (--next < 0) fidget(me.getRandom());
    return true;
  }

  /** Or they'd walk out of your house again */
  private boolean sees(Vec3 there) {
    var line = new ClipContext(
      there.add(0, 1.6, 0),
      friend.getEyePosition(),
      ClipContext.Block.COLLIDER,
      ClipContext.Fluid.NONE,
      me
    );
    return me.level().clip(line).getType() == HitResult.Type.MISS;
  }

  private void fidget(RandomSource random) {
    next = random.nextInt(20, 100);
    switch (random.nextInt(8)) {
      case 0 -> sneaks = 24;
      case 1 -> me.setJumping(true);
      case 2 -> me.swing(InteractionHand.MAIN_HAND);
      case 3 -> me.getInventory().selected = random.nextInt(9);
      case 4, 5 -> spot = Land.somewhere(
        me.serverLevel(),
        friend.position(),
        2,
        5
      )
        .filter(this::sees)
        .orElse(null);
      default -> {
        glance = random.nextInt(10, 40);
        me.eyes.around();
      }
    }
  }
}
