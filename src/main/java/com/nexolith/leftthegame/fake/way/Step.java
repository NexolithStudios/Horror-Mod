package com.nexolith.leftthegame.fake.way;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** One block further on the way */
public record Step(int x, int y, int z, float floor, Move how) {
  public enum Move {
    WALK,
    JUMP,
    DROP,
    /** Over a hole one block wide */
    LEAP,
    SWIM,
    CLIMB,
    /** Up on a block they put under their own feet */
    PILE,
  }

  public Vec3 center() {
    return new Vec3(x + 0.5, y + floor, z + 0.5);
  }

  public BlockPos pos() {
    return new BlockPos(x, y, z);
  }
}
