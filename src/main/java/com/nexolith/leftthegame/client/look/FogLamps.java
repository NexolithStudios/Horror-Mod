package com.nexolith.leftthegame.client.look;

import com.nexolith.leftthegame.client.collector.Presence;
import com.nexolith.leftthegame.client.held.Glow;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** The warm lights you can see, which glow in the fog */
final class FogLamps {

  private static final Pattern COLD = Pattern.compile(
    "soul|sea_lantern|end_rod|portal|beacon|conduit"
  );
  /** How far each one has faded in, so none of them pop */
  private static final Map<BlockPos, Float> GLOW = new HashMap<>();
  private static Set<BlockPos> near = Set.of();

  static void tick(Player player) {
    if (player.level().getGameTime() % 10 == 0) near = find(player);
    near.forEach(pos -> GLOW.putIfAbsent(pos, 0F));
    GLOW.replaceAll((pos, glow) -> {
      boolean on = near.contains(pos) && sees(player, pos);
      return Mth.approach(glow, on ? 1 : 0, 0.1F);
    });
    GLOW.values().removeIf(glow -> glow == 0);
  }

  static void clear() {
    GLOW.clear();
    near = Set.of();
  }

  /** The nearest six, which leaves room for two that are fading out */
  private static Set<BlockPos> find(Player player) {
    Level level = player.level();
    Set<BlockPos> found = new HashSet<>();
    BlockPos eye = BlockPos.containing(player.getEyePosition());
    for (BlockPos pos : BlockPos.withinManhattan(eye, 14, 7, 14)) {
      var state = level.getBlockState(pos);
      if (state.getLightEmission(level, pos) < 10) continue;
      if (COLD.matcher(state.getBlock().getDescriptionId()).find()) continue;
      // A pool of lava counts as a few lights, not as fifty
      int gap = state.getFluidState().is(FluidTags.LAVA) ? 5 : 2;
      if (found.stream().anyMatch(p -> p.closerThan(pos, gap))) continue;
      found.add(pos.immutable());
      if (found.size() == 6) break;
    }
    return found;
  }

  /** Without this, torches would shine through walls */
  private static boolean sees(Player player, BlockPos pos) {
    var look = new ClipContext(
      player.getEyePosition(),
      pos.getCenter(),
      ClipContext.Block.VISUAL,
      ClipContext.Fluid.NONE,
      player
    );
    var hit = player.level().clip(look);
    return (
      hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos)
    );
  }

  /** Where each is from the camera and how bright it is, four to a matrix */
  static Matrix4f[] pack(Vec3 camera) {
    Matrix4f[] packed = { new Matrix4f().zero(), new Matrix4f().zero() };
    int i = 0;
    for (Vector4f red : Presence.glow(camera)) packed[0].setColumn(i++, red);
    for (Glow.Carried held : Glow.flames(camera)) {
      if (i == 3) break;
      if (COLD.matcher(held.name()).find()) continue;
      var at = held.hand().subtract(camera).toVector3f();
      // A third of what a placed one gets, or you couldn't see their face
      packed[0].setColumn(i++, new Vector4f(at, held.level() / 45F));
    }
    for (var lamp : GLOW.entrySet()) {
      if (i == 8) break;
      var at = lamp.getKey().getCenter().subtract(camera).toVector3f();
      packed[i / 4].setColumn(i % 4, new Vector4f(at, lamp.getValue()));
      i++;
    }
    return packed;
  }
}
