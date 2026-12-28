package com.nexolith.leftthegame.entity;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Where he can stand */
final class Spots {

  /** The farthest dark spot they could see, if they weren't looking the other way */
  static Optional<Vec3> find(ServerPlayer player, double distance) {
    ServerLevel level = player.serverLevel();
    Vec3 other = null;
    for (int i = 0; i < 60; i++) {
      double angle = level.random.nextDouble() * Mth.TWO_PI;
      // You can't see far in a forest, so every try is a bit closer
      double far = Math.max(distance * (1 - i / 100.0), 14);
      int x = Mth.floor(player.getX() + Math.cos(angle) * far);
      int z = Mth.floor(player.getZ() + Math.sin(angle) * far);
      // Asking about chunks that are still loading would freeze the game
      if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) continue;
      int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
      BlockPos pos = new BlockPos(x, y, z);
      var ground = level.getBlockState(pos.below());
      if (Math.abs(y - player.getY()) > 14) continue;
      if (ground.is(BlockTags.LOGS)) continue;
      if (!ground.getFluidState().isEmpty()) continue;
      if (level.getBrightness(LightLayer.BLOCK, pos) > 3) continue;
      Vec3 spot = pos.getBottomCenter();
      if (looking(player, spot) > 0.2) continue;
      boolean sees = sees(player, spot);
      // Best is where you'd still see him when he drops onto all his limbs
      if (sees && clear(player, spot.add(0, 2, 0))) return Optional.of(spot);
      if (sees || other == null) other = spot;
    }
    // In a room without windows he just waits outside
    return Optional.ofNullable(other);
  }

  /** 1 when he's in the middle of their screen, -1 when he's right behind them */
  static double looking(ServerPlayer player, Vec3 spot) {
    Vec3 to = spot.add(0, 4, 0).subtract(player.getEyePosition());
    return player.getLookAngle().dot(to.normalize());
  }

  /** Standing up or bent down, either one will do */
  static boolean sees(ServerPlayer player, Vec3 spot) {
    return (
      clear(player, spot.add(0, 5.4, 0)) || clear(player, spot.add(0, 3, 0))
    );
  }

  static boolean clear(ServerPlayer player, Vec3 to) {
    var look = new ClipContext(
      player.getEyePosition(),
      to,
      ClipContext.Block.VISUAL,
      ClipContext.Fluid.NONE,
      player
    );
    return player.level().clip(look).getType() == HitResult.Type.MISS;
  }
}
