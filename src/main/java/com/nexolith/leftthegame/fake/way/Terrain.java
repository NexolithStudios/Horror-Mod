package com.nexolith.leftthegame.fake.way;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Reads blocks, but never waits for land that isn't loaded */
public final class Terrain {

  private static final BlockState AIR = Blocks.AIR.defaultBlockState();

  private final ServerLevel level;
  private final int bottom;
  private final int top;

  @Nullable
  private LevelChunk chunk;

  private int chunkX;
  private int chunkZ;
  private boolean known;

  public Terrain(ServerLevel level) {
    this.level = level;
    bottom = level.getMinBuildHeight();
    top = level.getMaxBuildHeight();
  }

  /** Once per tick, what was loaded may be gone by now */
  public void refresh() {
    known = false;
    chunk = null;
  }

  /** Null where nothing is loaded and below the world */
  @Nullable
  public BlockState state(int x, int y, int z) {
    if (y < bottom) return null;
    LevelChunk chunk = chunk(x >> 4, z >> 4);
    if (chunk == null) return null;
    if (y >= top) return AIR;
    LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
    if (section.hasOnlyAir()) return AIR;
    return section.getBlockState(x & 15, y & 15, z & 15);
  }

  @Nullable
  public BlockState state(BlockPos pos) {
    return state(pos.getX(), pos.getY(), pos.getZ());
  }

  public Ground ground(int x, int y, int z) {
    BlockState state = state(x, y, z);
    return state == null ? Ground.UNKNOWN : Ground.of(state);
  }

  public Ground ground(BlockPos pos) {
    return ground(pos.getX(), pos.getY(), pos.getZ());
  }

  /** Feet and head fit here and there's a floor, or water to swim in */
  public boolean stands(int x, int y, int z) {
    if (!ground(x, y + 1, z).open()) return false;
    return switch (ground(x, y, z).kind()) {
      case LOW, WATER, LADDER -> true;
      case OPEN, DOOR -> ground(x, y - 1, z).is(Ground.Kind.FULL);
      default -> false;
    };
  }

  public boolean stands(BlockPos pos) {
    return stands(pos.getX(), pos.getY(), pos.getZ());
  }

  /**
   * Where the land ends, not counting leaves. The game looks right through
   * powder snow, but whoever is below it isn't outside yet
   */
  public int surface(int x, int z) {
    LevelChunk chunk = chunk(x >> 4, z >> 4);
    if (chunk == null) return bottom;
    var ground = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
    int land = chunk.getHeight(ground, x & 15, z & 15) + 1;
    int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15) + 1;
    while (y > land && !powder(x, y - 1, z)) y--;
    return y;
  }

  private boolean powder(int x, int y, int z) {
    BlockState state = state(x, y, z);
    return state != null && state.is(Blocks.POWDER_SNOW);
  }

  /** Whether an eye finds somebody who stands here, or who just dug this */
  public boolean seen(Vec3 eye, int x, int y, int z) {
    for (int i = 0; i < 4; i++) {
      double dx = (i & 1) == 0 ? 0.2 : 0.8;
      double dz = (i & 2) == 0 ? 0.2 : 0.8;
      var hit = level.clip(
        new ClipContext(
          eye,
          new Vec3(x + dx, y + 1.62, z + dz),
          ClipContext.Block.COLLIDER,
          ClipContext.Fluid.NONE,
          CollisionContext.empty()
        )
      );
      if (hit.getType() == HitResult.Type.MISS) return true;
      BlockPos pos = hit.getBlockPos();
      boolean here = pos.getX() == x && pos.getZ() == z;
      if (here && (pos.getY() == y || pos.getY() == y + 1)) return true;
    }
    return false;
  }

  public boolean loaded(int x, int z) {
    return chunk(x >> 4, z >> 4) != null;
  }

  @Nullable
  private LevelChunk chunk(int x, int z) {
    if (!known || x != chunkX || z != chunkZ) {
      chunk = level.getChunkSource().getChunkNow(x, z);
      chunkX = x;
      chunkZ = z;
      known = true;
    }
    return chunk;
  }
}
