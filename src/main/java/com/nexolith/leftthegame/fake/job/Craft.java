package com.nexolith.leftthegame.fake.job;

import com.nexolith.leftthegame.fake.FakePlayer;
import com.nexolith.leftthegame.fake.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Puts the crafting table or furnace down, makes everything they can, and takes it along again */
public final class Craft {

  private final FakePlayer me;
  /** Null for things that don't need one */
  private final Block table;
  private final BlockPos spot;
  private final int end;
  private int wait = 40;

  private Craft(FakePlayer me, Block table, BlockPos spot) {
    this.me = me;
    this.table = table;
    this.spot = spot;
    end = me.tickCount + 600;
  }

  /** Null when there's no room for it */
  static Job start(FakePlayer me, Block table) {
    BlockPos at = me.blockPosition();
    BlockPos spot = BlockPos.findClosestMatch(at, 2, 1, pos ->
      Land.free(me.serverLevel(), pos)
    )
      .map(BlockPos::immutable)
      .orElse(table == null ? at : null);
    return spot == null
      ? null
      : new Job("craft", new Craft(me, table, spot)::tick);
  }

  private boolean tick() {
    boolean there = table != null && me.level().getBlockState(spot).is(table);
    Goal goal = Goal.ALL.stream()
      .filter(g -> g.table() == table && !g.owned(me) && g.paid(me))
      .findFirst()
      .orElse(null);
    if (goal == null || me.tickCount > end) return (
      (there && me.hands.mine(spot)) || me.walk.loot()
    );
    if (table != null && !there) {
      me.hands.place(table.asItem(), spot);
      return true;
    }
    if (there) me.eyes.at(Vec3.atCenterOf(spot));
    if (--wait < 0) {
      goal.make(me);
      wait = me.getRandom().nextInt(30, 60);
    }
    return true;
  }
}
