package com.nexolith.leftthegame.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** You saw him. He drops onto all his limbs, runs, and is gone once you lose sight of him */
final class Escape {

  /** Blocks per tick, twice as fast as you can sprint */
  private static final double SPEED = 0.6;

  private final CollectorEntity him;
  private final ServerPlayer player;
  /** Where he wants to go, and where he goes because there's a tree in the way */
  private Vec3 goal, way;
  private int ticks, hidden;

  Escape(CollectorEntity him, ServerPlayer player) {
    this.him = him;
    this.player = player;
    // Minecraft uses this one for crawling too
    him.setPose(Pose.SWIMMING);
  }

  /** False once he's gone */
  boolean tick() {
    // First he stares at you, for as long as the animation does
    if (++ticks < 14) return true;
    Vec3 at = him.position();
    if (goal == null) goal = way = route(at);
    way = around(at, way, goal);
    hidden = seen(at) ? 0 : hidden + 1;
    if (way == null || hidden > 15 || ticks > 110) return false;
    float yaw = (float) Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG;
    float turned = Mth.approachDegrees(him.getYRot(), yaw, 35);
    him.setYRot(turned);
    him.setYHeadRot(turned);
    him.setYBodyRot(turned);
    // He never runs backwards
    boolean ready = Mth.degreesDifferenceAbs(turned, yaw) < 60;
    if (ready) him.setPos(step(at, way));
    return true;
  }

  /** He tries every way in his head and takes the one where you see the most of him */
  private Vec3 route(Vec3 from) {
    Vec3 away = from.subtract(player.position()).multiply(1, 0, 1).normalize();
    Vec3 best = away;
    double most = 0;
    for (int turn = -80; turn <= 80; turn += 20) {
      Vec3 goal = away.yRot(turn * Mth.DEG_TO_RAD);
      Vec3 way = goal;
      Vec3 at = from;
      double seen = 0;
      for (int i = 0; i < 70; i++) {
        way = around(at, way, goal);
        if (way == null) break;
        at = step(at, way);
        if (seen(at)) seen += 1 / at.distanceToSqr(player.position());
      }
      if (seen > most) best = goal;
      most = Math.max(most, seen);
    }
    return best;
  }

  /** Straight to his goal if he can, but he doesn't turn back */
  private Vec3 around(Vec3 at, Vec3 way, Vec3 goal) {
    Vec3 best = null;
    double most = 0;
    for (int turn = 0; turn < 360; turn += 20) {
      Vec3 to = goal.yRot(turn * Mth.DEG_TO_RAD);
      double good = to.dot(goal) + to.dot(way);
      if (good <= most || blocked(at, to)) continue;
      best = to;
      most = good;
    }
    return best;
  }

  /** A trunk, a cliff, or so far away that everything stands still */
  private boolean blocked(Vec3 at, Vec3 way) {
    for (int i = 1; i < 6; i++) {
      double up = up(at, way.scale(SPEED * i));
      if (up > 3 || up < -6) return true;
    }
    return false;
  }

  /** He's long, so he glides over blocks instead of hopping */
  private Vec3 step(Vec3 at, Vec3 way) {
    double up = 0;
    for (int i = -1; i < 3; i++) up += up(at, way.scale(i)) / 4;
    return at.add(way.x * SPEED, Mth.clamp(up, -1, 1), way.z * SPEED);
  }

  /** How much higher the ground is over there */
  private double up(Vec3 at, Vec3 step) {
    BlockPos to = BlockPos.containing(at.add(step));
    var level = player.serverLevel();
    if (!level.isPositionEntityTicking(to)) return 99;
    var top = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
    return level.getHeight(top, to.getX(), to.getZ()) - at.y;
  }

  private boolean seen(Vec3 at) {
    return Spots.clear(player, at.add(0, 2, 0));
  }
}
