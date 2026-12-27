package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Bag;
import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Ground.Kind;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Three blocks down and a lid on top, everyone's first night */
final class Hide implements Job {

  private static final int DEEP = 3;

  @Nullable
  private BlockPos top;
  private int fails;
  private boolean out;
  private boolean waited;

  @Override
  public Act next(Body me, boolean worked) {
    if (!worked) fails++;
    if (out || !Plan.dark(me) || fails > 3) return leave(me);
    // Still falling, their head is where the lid goes
    if (!me.onGround()) return Do.pause(2);
    if (top == null) {
      top = hole(me);
      return top == null ? null : Do.walk(Goal.at(top));
    }
    BlockPos feet = me.blockPosition();
    if (!feet.equals(top.below(DEEP))) {
      BlockPos bottom = bottom(me);
      // Standing right on the edge
      if (!feet.equals(bottom)) return Do.walk(Goal.at(bottom));
      return Do.dig(bottom.below());
    }
    BlockPos lid = feet.above(2);
    if (!me.terrain.ground(lid).open()) {
      return Do.pause(60 + me.getRandom().nextInt(200));
    }
    if (me.bag.find(Bag::rubble) < 0) return dirt(me);
    me.mind.talk.maybe("hide", 0.3F);
    return Do.place(lid, Bag::rubble);
  }

  @Override
  public boolean waits() {
    return true;
  }

  /** At the bottom of it, and only the lid may be missing */
  boolean inside(Body me) {
    return top != null && me.blockPosition().equals(top.below(DEEP));
  }

  /** It's morning, or this hole wasn't a good idea */
  @Nullable
  private Act leave(Body me) {
    if (out || top == null || me.getY() > top.getY() - 1) return null;
    out = true;
    return Do.digTo(Goal.near(top, 2));
  }

  /** As far down as they got until now */
  private BlockPos bottom(Body me) {
    BlockPos pos = top;
    while (
      pos.getY() > top.getY() - DEEP && me.terrain.ground(pos.below()).open()
    ) {
      pos = pos.below();
    }
    return pos;
  }

  /** Nothing for the lid yet: waits for what's falling, then digs some more */
  @Nullable
  private Act dirt(Body me) {
    waited = !waited;
    if (waited) return Do.pause(15);
    for (Direction side : Direction.Plane.HORIZONTAL) {
      BlockPos wall = me.blockPosition().relative(side);
      if (!me.terrain.ground(wall).open() && loose(me, wall)) {
        return Do.dig(wall);
      }
    }
    return null;
  }

  /** Close by, nothing too hard, and nothing hollow or wet below */
  @Nullable
  static BlockPos hole(Body me) {
    BlockPos feet = me.blockPosition();
    BlockPos best = null;
    double close = Double.MAX_VALUE;
    for (BlockPos pos : BlockPos.betweenClosed(
      feet.offset(-6, -2, -6),
      feet.offset(6, 2, 6)
    )) {
      double far = pos.distSqr(feet);
      if (far >= close || !soft(me, pos)) continue;
      best = pos.immutable();
      close = far;
    }
    return best;
  }

  private static boolean soft(Body me, BlockPos pos) {
    if (!me.terrain.stands(pos)) return false;
    for (int i = 1; i <= DEEP; i++) {
      if (!loose(me, pos.below(i))) return false;
    }
    return me.terrain.ground(pos.below(DEEP + 1)).is(Kind.FULL);
  }

  /** Hands are enough for it, or they have something better */
  private static boolean loose(Body me, BlockPos pos) {
    BlockState state = me.terrain.state(pos);
    if (state == null) return false;
    boolean hard = state.requiresCorrectToolForDrops();
    if (hard && !me.bag.has(Mine.PICKAXE)) return false;
    return Spots.digs(me, pos);
  }
}
