package com.nexolith.leftthegame.fake.job;

import com.nexolith.leftthegame.fake.FakePlayer;
import com.nexolith.leftthegame.fake.Land;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Digs stairs to a block, so they can always walk back up */
public final class Tunnel {

  private final FakePlayer me;
  /** What the stairs stand on. That has to stay */
  final Set<BlockPos> floor = new HashSet<>();
  private BlockPos step;
  private Direction way;
  private int dark, fails, steps;

  public Tunnel(FakePlayer me) {
    this.me = me;
    way = me.getDirection();
  }

  /** False when it can't go on: water, lava, a cave, or something that was built */
  public boolean to(BlockPos target) {
    BlockPos at = me.blockPosition();
    if (step == null || at.equals(step) || at.distManhattan(step) > 3) {
      boolean light = me.level().getMaxLocalRawBrightness(at) > 3;
      if (!light && me.count(Items.TORCH) > 0 && ++dark < 40) {
        me.hands.place(Items.TORCH, at);
        return true;
      }
      dark = 0;
      step = next(at, target);
      if (step == null || ++steps > 60) return false;
      floor.add(at.below());
      floor.add(step.below());
    }
    // From the top, or they couldn't see what they're doing
    BlockPos high = step.getY() < at.getY() ? step.above(2) : at.above(2);
    boolean flat = step.getY() == at.getY();
    for (BlockPos pos : List.of(
      flat ? step.above() : high,
      step.above(),
      step
    )) {
      if (open(pos)) continue;
      return Land.safe(me.serverLevel(), pos) && me.hands.mine(pos);
    }
    if (me.walk.to(Vec3.atBottomCenterOf(step), 0.3)) return true;
    if (me.blockPosition().equals(step)) return true;
    // Someone else dug there too
    step = null;
    return ++fails < 5;
  }

  /** Towards it. When it's right below, the stairs go round and round */
  private BlockPos next(BlockPos at, BlockPos target) {
    BlockPos to = target.subtract(at);
    boolean below = to.getX() == 0 && to.getZ() == 0;
    Direction there = Direction.getNearest(to.getX(), 0, to.getZ());
    way = below || there == way.getOpposite() ? way.getClockWise() : there;
    for (int i = 0; i < 4; i++) {
      BlockPos next = at.relative(way).above(Integer.signum(to.getY()));
      boolean used = floor.contains(next) || floor.contains(next.above());
      if (!used && !open(next.below())) return next;
      way = way.getClockWise();
    }
    // On top of a tree the only way is down
    return me.level().getBlockState(at.below()).is(BlockTags.LOGS)
      ? at.below()
      : null;
  }

  private boolean open(BlockPos pos) {
    return me
      .level()
      .getBlockState(pos)
      .getCollisionShape(me.level(), pos)
      .isEmpty();
  }
}
