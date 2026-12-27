package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Bag;
import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Ground.Kind;
import com.nexolith.leftthegame.fake.way.Legs.Pace;
import com.nexolith.leftthegame.memory.Built;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

/** Digs stairs down, then a tunnel, and takes every ore along */
final class Mine implements Job {

  private final Predicate<Body> enough;
  private final int depth;

  private Direction way = Direction.NORTH;
  @Nullable
  private BlockPos entrance;
  private boolean looked;
  private boolean moved;
  @Nullable
  private BlockPos ore;
  /** Digs that one right now */
  private boolean digs;
  @Nullable
  private BlockPos light;
  private int blocked;
  private int steps;
  private int wet;
  /** Closes the hole behind them, for nights */
  private int open;

  Mine(Predicate<Body> enough, int depth, boolean close) {
    this.enough = enough;
    this.depth = depth;
    open = close ? 2 : 0;
  }

  @Override
  public Act next(Body me, boolean worked) {
    if (enough.test(me) || !me.bag.has(PICKAXE)) return null;
    if (me.bag.free() < 2) return me.bag.junk() < 0 ? null : Do.toss();
    // There's water in here, so out of it or somewhere else
    if (me.isInWater()) {
      return ++wet > 2 ? null : Do.digTo(Goal.shore(me.terrain));
    }
    if (!worked && ore != null) me.eyes().giveUp(ore);
    if (!worked && moved && ++blocked > 4) return null;
    if (worked && moved) blocked = 0;
    ore = null;
    digs = false;
    moved = false;
    if (me.bag.count(Items.RAW_IRON) > 0) me.mind.talk.once("iron", 0.6F);
    if (me.bag.count(Items.DIAMOND) > 0) me.mind.talk.once("diamond", 1);
    if (entrance == null) return start(me);

    BlockPos feet = me.blockPosition();
    Act shut = shut(me, feet);
    if (shut != null) return shut;
    // Light first, nobody digs where they can't see anything
    if (dark(me, feet)) {
      light = feet;
      // Makes some more before they go on
      if (outOfTorches(me)) return null;
      boolean has = me.bag.count(Items.TORCH) > 0;
      BlockPos spot = has ? Spots.torch(me, way) : null;
      if (spot != null) return Do.place(spot, it -> it.is(Items.TORCH));
    }
    ore = ore(me);
    if (ore != null) {
      digs = me.hands.reaches(ore);
      return digs ? Do.dig(ore) : Do.reach(ore, true);
    }
    var drop = me.eyes().drop(6, item -> true);
    if (drop != null) return new Fetch(drop);

    BlockPos next = next(me, feet);
    if (next == null) return null;
    steps++;
    moved = true;
    return Do.walk(Goal.step(next), Pace.WALK, true);
  }

  @Override
  public boolean pays() {
    return digs;
  }

  /** The nearest one that's fine to take */
  @Nullable
  private static BlockPos ore(Body me) {
    for (int i = 0; i < 9; i++) {
      BlockPos ore = me.eyes().block(6, state -> wants(me, state));
      if (ore == null || safe(me, ore)) return ore;
      me.eyes().giveUp(ore);
    }
    return null;
  }

  /** Nobody's home, and not worth getting wet, burned or falling for */
  private static boolean safe(Body me, BlockPos ore) {
    BlockPos floor = me.blockPosition().below();
    boolean hole =
      ore.equals(floor) && !me.terrain.ground(ore.below()).is(Kind.FULL);
    BlockState state = me.terrain.state(ore);
    return (
      !hole &&
      state != null &&
      me.hands.may(ore, state) &&
      !me.hands.touches(ore, FluidTags.WATER)
    );
  }

  /** Not into the lake and not under somebody's house */
  @Nullable
  private Act start(Body me) {
    BlockPos feet = me.blockPosition();
    Direction down = Spots.stairs(me, feet);
    boolean below =
      feet.getY() <= depth && !Built.near(me.serverLevel(), feet);
    if (down != null || below || looked) {
      way = down != null ? down : me.getDirection();
      entrance = feet;
      return Do.pause(1);
    }
    looked = true;
    BlockPos spot = Spots.mine(me);
    return spot == null ? null : Do.walk(Goal.at(spot));
  }

  /** Straight on if that works, nobody digs perfectly straight forever */
  @Nullable
  private BlockPos next(Body me, BlockPos feet) {
    boolean down = feet.getY() > depth;
    boolean left = me.getRandom().nextBoolean();
    boolean bored = !down && steps % 30 == 29;
    for (Direction side : new Direction[] {
      bored ? null : way,
      left ? way.getCounterClockWise() : way.getClockWise(),
      left ? way.getClockWise() : way.getCounterClockWise(),
      way.getOpposite(),
    }) {
      if (side == null) continue;
      BlockPos next = feet.relative(side);
      // A dead end, there's nothing new where they came from
      if (side == way.getOpposite() && me.terrain.stands(next)) continue;
      if (down && Spots.step(me, next.below(), true)) {
        way = side;
        return next.below();
      }
      if (Spots.step(me, next, false)) {
        way = side;
        return next;
      }
    }
    return null;
  }

  static final Predicate<ItemStack> PICKAXE = stack ->
    stack.is(ItemTags.PICKAXES);

  /** Ores their best pickaxe gets something out of */
  static boolean wants(Body me, BlockState state) {
    if (!state.is(Tags.Blocks.ORES)) return false;
    for (ItemStack stack : me.getInventory().items) {
      if (PICKAXE.test(stack) && stack.isCorrectToolForDrops(state)) {
        return true;
      }
    }
    return false;
  }

  /** Torches don't reach far down here, so people put up a lot of them */
  private boolean dark(Body me, BlockPos feet) {
    return (
      (light == null || !light.closerThan(feet, 5)) &&
      me.level().getBrightness(LightLayer.BLOCK, feet) < 10 &&
      covered(me)
    );
  }

  private static boolean covered(Body me) {
    var level = me.level();
    return level.getBrightness(LightLayer.SKY, me.blockPosition()) < 6;
  }

  /** None left down here, but everything they need for new ones */
  static boolean outOfTorches(Body me) {
    return covered(me) && me.bag.count(Items.TORCH) == 0 && moreTorches(me);
  }

  /** Coal and a bit of wood for new ones */
  static boolean moreTorches(Body me) {
    return (
      me.bag.count(ItemTags.COALS) > 0 && Recipes.can(me, Items.TORCH)
    );
  }

  /** Two blocks into the stairs behind them, nothing follows through that */
  @Nullable
  private Act shut(Body me, BlockPos feet) {
    if (open == 0 || steps < 4) return null;
    BlockPos hole = feet.relative(way.getOpposite()).above(3 - open);
    open--;
    return Do.place(hole, Bag::rubble);
  }
}
