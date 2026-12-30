package com.nexolith.leftthegame.fake.job;

import com.nexolith.leftthegame.fake.FakePlayer;
import com.nexolith.leftthegame.fake.Land;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Puts their bed down, sleeps in it and takes it along in the morning */
public final class Sleep {

  private final FakePlayer me;
  private final Optional<BlockPos> spot;
  private final int end;

  public Sleep(FakePlayer me) {
    this.me = me;
    end = me.tickCount + 600;
    // They stand north of it, so the pillow ends up in the south
    spot = BlockPos.findClosestMatch(
      me.blockPosition(),
      5,
      2,
      pos -> free(pos) && free(pos.north()) && free(pos.south())
    ).map(BlockPos::immutable);
  }

  public boolean tick() {
    if (spot.isEmpty()) return false;
    BlockPos bed = spot.get();
    boolean there = me.level().getBlockState(bed).is(Blocks.WHITE_BED);
    boolean night = me.level().isNight() && me.tickCount < end;
    if (!night) return (there && me.hands.mine(bed.south())) || me.walk.loot();
    if (there) {
      if (me.tickCount % 20 == 0) me.hands.click(
        bed,
        InteractionHand.MAIN_HAND
      );
    } else if (!me.walk.to(Vec3.atBottomCenterOf(bed.north()), 0.4)) {
      // A step back, in case they're in the way
      if (me.hands.place(Items.WHITE_BED, bed)) me.zza = -1;
    }
    return true;
  }

  private boolean free(BlockPos pos) {
    return Land.free(me.serverLevel(), pos);
  }
}
