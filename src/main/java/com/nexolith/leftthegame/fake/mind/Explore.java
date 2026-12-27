package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.body.Mouse;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Legs.Pace;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Off to somewhere new, until they find what they're looking for */
final class Explore implements Job {

  private final Predicate<Body> found;
  private int turns;
  private float yaw;
  @Nullable
  private BlockPos from;

  Explore(Predicate<Body> found) {
    this.found = found;
  }

  @Override
  public Act next(Body me, boolean worked) {
    var random = me.getRandom();
    if (turns == 0) yaw = start(me);
    // Not back to where they just came running from
    BlockPos danger = me.legs.danger();
    if (danger != null) {
      yaw = Mouse.yawOf(me.position().subtract(Vec3.atCenterOf(danger)));
    }
    if (turns > 0 && found.test(me)) return null;
    if (++turns > 5) return null;
    // Still at the same place, so they have to dig their way out
    BlockPos here = me.blockPosition();
    boolean stuck = !worked && from != null && from.closerThan(here, 4);
    boolean dig = stuck || Spots.below(me);
    from = here;
    for (int i = 0; i < 14; i++) {
      float off = (worked ? 25 : 70) * (float) random.nextGaussian();
      double turn = Math.toRadians(yaw + off);
      int far = 30 - i;
      int x = me.getBlockX() - (int) Math.round(far * Math.sin(turn));
      int z = me.getBlockZ() + (int) Math.round(far * Math.cos(turn));
      if (!me.terrain.loaded(x, z)) continue;
      int y = Spots.land(me, x, z, me.level().getMinBuildHeight());
      BlockPos pos = new BlockPos(x, y, z);
      if (!me.level().getFluidState(pos).isEmpty()) {
        // Swimming across the sea isn't fun, unless they're in the middle
        if (!me.afloat()) continue;
        pos = pos.atY(me.getBlockY());
      }
      yaw += off / 2;
      Act walk = Do.walk(Goal.near(pos, 4), Pace.NORMAL, dig);
      return Do.within(dig ? 2000 : 700, walk);
    }
    // Water everywhere, so the other way
    yaw += 120;
    return worked ? Do.pause(5) : null;
  }

  /** Anywhere, but back again if they're far from home */
  private static float start(Body me) {
    float any = 60 * (float) me.getRandom().nextGaussian();
    BlockPos home = me.person.notes.home;
    float roam = me.habits.roam();
    boolean close =
      home != null &&
      !me.afloat() &&
      home.closerToCenterThan(me.position(), roam);
    if (home == null || close) {
      return me.getYRot() + any;
    }
    Vec3 way = Vec3.atCenterOf(home).subtract(me.position());
    return Mouse.yawOf(way) + any / 2;
  }
}
