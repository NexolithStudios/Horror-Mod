package com.nexolith.leftthegame.fake.job;

import com.nexolith.leftthegame.fake.FakePlayer;
import com.nexolith.leftthegame.fake.Land;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.Vec3;

/** Takes the trunk of the closest tree */
public final class Chop {

  private final FakePlayer me;
  private final List<BlockPos> logs = new ArrayList<>();
  private BlockPos base;

  public Chop(FakePlayer me) {
    this.me = me;
    Land.find(me, 24, 8, this::tree).ifPresent(found -> {
      base = found;
      for (BlockPos pos = base; log(pos); pos = pos.above()) logs.add(pos);
      // Everyone starts with the one at eye level
      Collections.swap(logs, 0, 1);
    });
  }

  public boolean tick() {
    if (logs.isEmpty()) return me.walk.loot();
    BlockPos next = logs.getFirst();
    boolean near = me.canInteractWithBlock(next, -0.3);
    if (near && me.hands.mine(next)) return true;
    // Once the bottom is gone they step in there and look up
    double close = log(base) ? 2.5 : 0.5;
    if (near) logs.removeFirst();
    else if (!me.walk.to(Vec3.atBottomCenterOf(base), close)) logs.clear();
    return true;
  }

  private boolean log(BlockPos pos) {
    return me.level().getBlockState(pos).is(BlockTags.LOGS);
  }

  /** At least four high, standing on dirt, with leaves on top */
  private boolean tree(BlockPos pos) {
    if (
      !log(pos) || !me.level().getBlockState(pos.below()).is(BlockTags.DIRT)
    ) return false;
    BlockPos top = pos;
    while (log(top.above())) top = top.above();
    return (
      top.getY() > pos.getY() + 2 &&
      me.level().getBlockState(top.above()).is(BlockTags.LEAVES)
    );
  }
}
