package com.nexolith.leftthegame.fake;

import com.nexolith.leftthegame.memory.WorldMemory;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

/** Finds things for them, but never near something that could've been built */
public final class Land {

  private static final List<TagKey<Block>> NATURAL = List.of(
    BlockTags.OVERWORLD_CARVER_REPLACEABLES,
    BlockTags.LOGS,
    BlockTags.ICE,
    Tags.Blocks.ORES
  );

  /** The closest one */
  public static Optional<BlockPos> find(
    FakePlayer me,
    int far,
    int high,
    Predicate<BlockPos> like
  ) {
    ServerLevel level = me.serverLevel();
    int[] tries = { 10 };
    return BlockPos.findClosestMatch(
      me.blockPosition(),
      far,
      high,
      pos ->
        tries[0] > 0 &&
        like.test(pos) &&
        level.isPositionEntityTicking(pos) &&
        tries[0]-- > 0 &&
        wild(level, pos)
    ).map(BlockPos::immutable);
  }

  /** Nothing within 6 blocks that nature didn't put there */
  public static boolean wild(ServerLevel level, BlockPos pos) {
    for (BlockPos near : BlockPos.withinManhattan(pos, 6, 6, 6)) {
      if (!natural(level, near)) return false;
    }
    return true;
  }

  /** Nothing a player placed either, even if it's just dirt */
  public static boolean natural(ServerLevel level, BlockPos pos) {
    BlockState state = level.getBlockState(pos);
    if (
      state.canBeReplaced() || state.getBlock() instanceof BushBlock
    ) return true;
    if (
      WorldMemory.get(level.getServer()).built.contains(pos.asLong())
    ) return false;
    if (state.is(BlockTags.LEAVES)) return !state
      .getOptionalValue(LeavesBlock.PERSISTENT)
      .orElse(false);
    return NATURAL.stream().anyMatch(state::is);
  }

  /** Room for one block, with ground below and nobody in it */
  public static boolean free(ServerLevel level, BlockPos pos) {
    BlockPos ground = pos.below();
    return (
      level.getBlockState(pos).canBeReplaced() &&
      level.getFluidState(pos).isEmpty() &&
      level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP) &&
      level.getEntities(null, new AABB(pos)).isEmpty()
    );
  }

  /** Nobody digs into water or lava, or through something that was built */
  public static boolean safe(ServerLevel level, BlockPos pos) {
    for (Direction side : Direction.values()) {
      if (!level.getFluidState(pos.relative(side)).isEmpty()) return false;
    }
    return natural(level, pos);
  }

  /** Somewhere up here, that far from a spot */
  public static Optional<Vec3> somewhere(
    ServerLevel level,
    Vec3 from,
    int near,
    int far
  ) {
    for (int i = 0; i < 20; i++) {
      float angle = level.random.nextFloat() * Mth.TWO_PI;
      int away = level.random.nextInt(near, far + 1);
      BlockPos pos = BlockPos.containing(
        from.add(Mth.cos(angle) * away, 0, Mth.sin(angle) * away)
      );
      if (!level.isPositionEntityTicking(pos)) continue;
      pos = level.getHeightmapPos(
        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
        pos
      );
      if (
        free(level, pos) && !level.getBlockState(pos.below()).is(BlockTags.LOGS)
      ) return Optional.of(Vec3.atBottomCenterOf(pos));
    }
    return Optional.empty();
  }
}
