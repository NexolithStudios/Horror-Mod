package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.body.Mouse;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Ground;
import com.nexolith.leftthegame.fake.way.Ground.Kind;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Good places to put something down */
final class Spots {

  /** For a table or a furnace: on the ground, close, and best right in front */
  @Nullable
  static BlockPos free(Body me) {
    BlockPos feet = me.blockPosition();
    BlockPos best = null;
    double least = Double.MAX_VALUE;
    for (BlockPos pos : BlockPos.betweenClosed(
      feet.offset(-3, -1, -3),
      feet.offset(3, 1, 3)
    )) {
      if (!fits(me, pos)) continue;
      Vec3 way = Vec3.atCenterOf(pos).subtract(me.position());
      double far = way.horizontalDistance();
      if (far < 1.1) continue;
      float off = Mth.wrapDegrees(Mouse.yawOf(way) - me.getYRot());
      double bother = Math.abs(off) / 40 + Math.abs(far - 1.8);
      if (bother >= least || !me.hands.puts(pos)) continue;
      least = bother;
      best = pos.immutable();
    }
    return best;
  }

  /** No room here, so a few steps on. Null once that didn't help */
  @Nullable
  static Act further(Body me, int tries) {
    if (tries > 3) return null;
    return Do.walk(Goal.away(me.blockPosition(), 4 * tries, me.terrain));
  }

  /** For a torch: behind them, so it never hangs where they dig next */
  @Nullable
  static BlockPos torch(Body me, Direction way) {
    BlockPos feet = me.blockPosition();
    BlockPos back = feet.relative(way.getOpposite());
    for (BlockPos pos : new BlockPos[] {
      back.above(2),
      back.above(),
      back,
      feet.relative(way.getClockWise()),
      feet.relative(way.getCounterClockWise()),
    }) {
      BlockState state = me.terrain.state(pos);
      if (state == null || !state.canBeReplaced()) continue;
      if (state.getFluidState().isEmpty() && me.hands.puts(pos)) return pos;
    }
    return null;
  }

  private static boolean fits(Body me, BlockPos pos) {
    BlockState state = me.terrain.state(pos);
    if (state == null || !state.canBeReplaced()) return false;
    if (!state.getFluidState().isEmpty() || me.eyes().gaveUp(pos)) {
      return false;
    }
    return (
      me.terrain.ground(pos.below()).is(Kind.FULL) &&
      me.terrain.ground(pos.above()).open()
    );
  }

  /** Under the ground, not just under a tree */
  static boolean below(Body me) {
    BlockPos feet = me.legs.feet();
    int y = feet.getY();
    return y < land(me, feet.getX(), feet.getZ(), y) - 2;
  }

  /** How high the land is there, without its trees and water */
  static int land(Body me, int x, int z, int least) {
    int y = me.terrain.surface(x, z);
    while (y > least) {
      BlockState below = me.terrain.state(x, y - 1, z);
      if (below == null) break;
      boolean tree = below.is(BlockTags.LOGS) || below.is(BlockTags.LEAVES);
      if (!tree && !below.canBeReplaced()) break;
      y--;
    }
    return y;
  }

  /** Dry and natural, or already open */
  static boolean digs(Body me, BlockPos pos) {
    BlockState state = me.terrain.state(pos);
    if (state == null || !state.getFluidState().isEmpty()) return false;
    if (Ground.of(state).open()) return true;
    return (
      me.hands.may(pos, state) && !me.hands.touches(pos, FluidTags.WATER)
    );
  }

  /** The next step of a tunnel, or of stairs if it goes down */
  static boolean step(Body me, BlockPos pos, boolean down) {
    return (
      digs(me, pos) &&
      digs(me, pos.above()) &&
      (!down || digs(me, pos.above(2))) &&
      !me.hands.falls(pos.above(down ? 3 : 2)) &&
      me.terrain.ground(pos.below()).is(Kind.FULL)
    );
  }

  /** Somewhere close where stairs into the ground get at least a few deep */
  @Nullable
  static BlockPos mine(Body me) {
    var random = me.getRandom();
    BlockPos feet = me.blockPosition();
    boolean below = below(me);
    for (int i = 0; i < 60; i++) {
      int far = i / 4;
      int x = feet.getX() + random.nextIntBetweenInclusive(-far, far);
      int z = feet.getZ() + random.nextIntBetweenInclusive(-far, far);
      int y = feet.getY();
      if (below) {
        y += far == 0 ? 0 : random.nextIntBetweenInclusive(-3, 3);
      } else {
        y = land(me, x, z, y - 9);
      }
      BlockPos pos = new BlockPos(x, y, z);
      if (Math.abs(y - feet.getY()) > 8) continue;
      if (!me.terrain.stands(pos) || !dry(me, pos)) continue;
      if (stairs(me, pos) != null) return pos;
    }
    return null;
  }

  private static boolean dry(Body me, BlockPos pos) {
    BlockState state = me.terrain.state(pos);
    return state != null && state.getFluidState().isEmpty();
  }

  /** Which way they go down best from here */
  @Nullable
  static Direction stairs(Body me, BlockPos pos) {
    Direction way = me.getDirection();
    for (int turn = 0; turn < 4; turn++) {
      boolean good = true;
      for (int i = 1; i <= 4 && good; i++) {
        good = step(me, pos.relative(way, i).below(i), true);
      }
      if (good) return way;
      way = way.getClockWise();
    }
    return null;
  }

  /** Which way a bed fits from here, foot end first */
  @Nullable
  static Direction bed(Body me) {
    BlockPos feet = me.blockPosition();
    Direction front = me.getDirection();
    for (Direction side : new Direction[] {
      front,
      front.getClockWise(),
      front.getCounterClockWise(),
      front.getOpposite(),
    }) {
      BlockPos foot = feet.relative(side);
      if (!fits(me, foot) || !fits(me, foot.relative(side))) continue;
      if (!me.hands.blocked(foot)) return side;
    }
    return null;
  }
}
