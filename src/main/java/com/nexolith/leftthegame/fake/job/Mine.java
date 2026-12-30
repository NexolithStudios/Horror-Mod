package com.nexolith.leftthegame.fake.job;

import com.nexolith.leftthegame.fake.FakePlayer;
import com.nexolith.leftthegame.fake.Land;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Digs up stone or ore until they have enough of it */
public final class Mine {

  private final FakePlayer me;
  private final TagKey<Block> what;
  private final TagKey<Item> item;
  private final int enough;
  private int end;
  private final Tunnel tunnel;
  private final Vec3 start;
  private BlockPos target;

  public Mine(
    FakePlayer me,
    TagKey<Block> what,
    TagKey<Item> item,
    int enough
  ) {
    this.me = me;
    this.what = what;
    this.item = item;
    this.enough = enough;
    end = me.tickCount + 3600;
    tunnel = new Tunnel(me);
    start = me.position();
  }

  public boolean tick() {
    if (me.count(item) >= enough || me.tickCount > end) return done();
    // Never straight down
    int feet = me.getBlockY();
    if (target == null || !there(target)) target = find(feet)
      .or(() -> find(-99))
      .orElse(null);
    if (target == null) return done();
    if (target.getY() >= feet && sees(target)) return me.hands.mine(target);
    return tunnel.to(target) || done();
  }

  private Optional<BlockPos> find(int lowest) {
    return Land.find(me, 16, 9, pos -> pos.getY() >= lowest && there(pos));
  }

  /** Back up the stairs with everything they found */
  private boolean done() {
    target = null;
    end = 0;
    return me.walk.loot() || me.walk.to(start, 2);
  }

  private boolean there(BlockPos pos) {
    return (
      me.level().getBlockState(pos).is(what) && !tunnel.floor.contains(pos)
    );
  }

  private boolean sees(BlockPos pos) {
    if (!me.canInteractWithBlock(pos, 0)) return false;
    var line = new ClipContext(
      me.getEyePosition(),
      Vec3.atCenterOf(pos),
      ClipContext.Block.OUTLINE,
      ClipContext.Fluid.NONE,
      me
    );
    return me.level().clip(line).getBlockPos().equals(pos);
  }
}
