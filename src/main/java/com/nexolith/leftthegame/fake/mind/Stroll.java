package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Legs.Pace;
import net.minecraft.core.BlockPos;

/** A few steps around something, nobody stares at a furnace for minutes */
final class Stroll implements Job {

  private static final int FAR = 9;

  private final BlockPos middle;
  private int turns;

  Stroll(BlockPos middle) {
    this.middle = middle;
  }

  @Override
  public Act next(Body me, boolean worked) {
    if (++turns > 4) return null;
    var random = me.getRandom();
    for (int i = 0; i < 8 && turns % 2 == 1; i++) {
      int x = middle.getX() + random.nextIntBetweenInclusive(-FAR, FAR);
      int z = middle.getZ() + random.nextIntBetweenInclusive(-FAR, FAR);
      if (!me.terrain.loaded(x, z)) continue;
      int y = Spots.land(me, x, z, middle.getY() - 4);
      BlockPos pos = new BlockPos(x, y, z);
      if (Math.abs(y - middle.getY()) > 3 || !me.terrain.stands(pos)) continue;
      if (!me.level().getFluidState(pos).isEmpty()) continue;
      Act walk = Do.walk(Goal.near(pos, 1), Pace.WALK, false);
      return Do.within(200, walk);
    }
    return Do.pause(20 + random.nextInt(60));
  }

  @Override
  public boolean waits() {
    return true;
  }
}
