package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.BedBlock;

/** Puts the bed down, lies in it until morning and takes it along again */
final class Sleep implements Job {

  private int fails;
  private int moves;
  private int walks;
  private boolean slept;

  @Override
  public Act next(Body me, boolean worked) {
    if (!worked && ++fails > 3) return null;
    BlockPos bed = bed(me);
    // Thunder is dark enough as well
    if (slept || me.level().isDay()) {
      if (!slept || bed == null || !me.hands.reaches(bed)) return null;
      slept = false;
      return Do.dig(bed);
    }
    if (bed == null) {
      if (!me.bag.has(stack -> stack.is(ItemTags.BEDS))) return null;
      Direction side = worked ? Spots.bed(me) : null;
      if (side == null) return Spots.further(me, ++moves);
      BlockPos spot = me.blockPosition().relative(side);
      me.person.notes.bed = spot;
      return Do.place(spot, stack -> stack.is(ItemTags.BEDS));
    }
    boolean close = bed.closerToCenterThan(me.position(), 2.5);
    if ((!close || !me.hands.reaches(bed)) && ++walks < 8) {
      // Right next to it if they can't see it from around the corner
      return Do.walk(Goal.near(bed, walks > 2 ? 1 : 1.8F));
    }
    // Flowers in front of it go away with a click, and it may be gone by then
    return close ? Do.within(100, lie(bed)) : null;
  }

  /** Nobody gets up again because it's boring */
  @Override
  public boolean waits() {
    return true;
  }

  /** Their own one, if it's close and nobody else lies in there */
  @Nullable
  static BlockPos bed(Body me) {
    BlockPos bed = me.person.notes.bed;
    if (bed == null || !bed.closerToCenterThan(me.position(), 40)) return null;
    var state = me.terrain.state(bed);
    if (state == null || !state.is(BlockTags.BEDS)) return null;
    boolean taken = state.getOptionalValue(BedBlock.OCCUPIED).orElse(false);
    return taken ? null : bed;
  }

  private Act lie(BlockPos bed) {
    return new Act() {
      private int since = -1;

      @Override
      public Result tick(Body me) {
        // Only runs while they're awake, so this is the next morning
        if (since >= 0) {
          slept = me.level().getGameTime() - since > 60;
          return slept ? Result.DONE : Result.FAILED;
        }
        if (me.hands.use(bed)) since = (int) me.level().getGameTime();
        return Result.GOING;
      }
    };
  }
}
