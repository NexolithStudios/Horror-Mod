package com.nexolith.leftthegame.client.look;

import com.nexolith.leftthegame.Config;
import com.nexolith.leftthegame.client.held.Glow;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Everything that burns around you. The game only knows that it's bright there, not where from */
public final class Lamps {

  /** These shine too, but not like a fire */
  public static final Pattern COLD = Pattern.compile(
    "soul|sea_|end_rod|portal|beacon|conduit|crying|anchor|verdant|pearl"
  );
  /** Held ones go first */
  private static final int MOST_HELD = 3;
  private static final int REACH = 22;

  private static final Minecraft MC = Minecraft.getInstance();
  private static final SimplexNoise WIND = new SimplexNoise(
    RandomSource.create(0)
  );

  /** How far each one has faded in, so none of them pop */
  private static final Map<Lamp, Float> GLOW = new HashMap<>();
  private static Set<Lamp> near = Set.of();

  /** Whole blocks of light have to look past their own sides */
  record Lamp(BlockPos pos, Vec3 flame, Color color, boolean whole) {}

  /** The shaders know them by their number */
  enum Color {
    WARM,
    RED,
    SOUL,
    HELD,
    HELD_SOUL,
  }

  /** One that's shining right now, seen from the camera. Whatever is too close to it throws no shadow */
  record Shining(Vector4f packed, Object id, float close) {}

  /** Runs while a piece of land gets built */
  @Nullable
  static Lamp of(BlockGetter level, BlockPos pos, BlockState state) {
    int light = state.getLightEmission(level, pos);
    boolean redstone = state.getBlock() instanceof RedstoneTorchBlock;
    if (light < 10 && !(redstone && light > 0)) return null;
    Color color = redstone ? Color.RED : Color.WARM;
    String name = state.getBlock().getDescriptionId();
    if (name.contains("soul")) color = Color.SOUL;
    else if (COLD.matcher(name).find()) return null;
    boolean whole = state.isSolidRender(level, pos);
    if (state.getFluidState().is(FluidTags.LAVA)) {
      if (!alone(level, pos)) return null;
      whole = true;
    } else if (whole && buried(level, pos)) return null;
    BlockPos spot = pos.immutable();
    return new Lamp(spot, flame(spot, state), color, whole);
  }

  /** A pool of lava counts as a few lamps, not as fifty */
  private static boolean alone(BlockGetter level, BlockPos pos) {
    if (!level.getBlockState(pos.above()).isAir()) return false;
    if ((pos.getX() & 3) == 0 && (pos.getZ() & 3) == 0) return true;
    return (
      !level.getFluidState(pos.west()).is(FluidTags.LAVA) &&
      !level.getFluidState(pos.north()).is(FluidTags.LAVA)
    );
  }

  private static boolean buried(BlockGetter level, BlockPos pos) {
    for (Direction side : Direction.values()) {
      BlockPos next = pos.relative(side);
      if (!level.getBlockState(next).isSolidRender(level, next)) return false;
    }
    return true;
  }

  /** A torch on a wall leans, so its flame isn't in the middle of the block */
  private static Vec3 flame(BlockPos pos, BlockState state) {
    Vec3 middle = pos.getCenter();
    Direction wall = null;
    if (state.getBlock() instanceof WallTorchBlock) {
      wall = state.getValue(WallTorchBlock.FACING);
    }
    if (state.getBlock() instanceof RedstoneWallTorchBlock) {
      wall = state.getValue(RedstoneWallTorchBlock.FACING);
    }
    if (wall != null) {
      return middle.add(-wall.getStepX() * 0.27, 0.32, -wall.getStepZ() * 0.27);
    }
    boolean torch =
      state.getBlock() instanceof TorchBlock ||
      state.getBlock() instanceof RedstoneTorchBlock;
    if (torch) return middle.add(0, 0.17, 0);
    boolean lantern = state.getBlock() instanceof LanternBlock;
    if (lantern && !state.getValue(LanternBlock.HANGING)) {
      return middle.add(0, -0.2, 0);
    }
    return middle;
  }

  static void tick(Vec3 eye) {
    near = Land.pieces()
      .stream()
      .flatMap(piece -> piece.lamps.stream())
      .filter(lamp -> lamp.flame.closerThan(eye, REACH))
      .sorted(Comparator.comparingDouble(lamp -> lamp.flame.distanceToSqr(eye)))
      // That leaves room for two that are fading out
      .limit(most() - 2)
      .collect(Collectors.toSet());
    near.forEach(lamp -> GLOW.putIfAbsent(lamp, 0F));
    GLOW.replaceAll((lamp, glow) ->
      Mth.approach(glow, near.contains(lamp) ? 1 : 0, speed(lamp.pos))
    );
    GLOW.values().removeIf(glow -> glow == 0);
  }

  /** The shaders have room for this many */
  private static int most() {
    return Config.low() ? 4 : 8;
  }

  /** A torch somebody broke goes out at once, one that's only too far away takes its time */
  private static float speed(BlockPos pos) {
    BlockState state = MC.level.getBlockState(pos);
    return state.getLightEmission(MC.level, pos) > 0 ? 0.08F : 0.4F;
  }

  static void clear() {
    GLOW.clear();
    near = Set.of();
  }

  static List<Shining> shining(Vec3 camera) {
    List<Shining> all = new ArrayList<>();
    Vec3 eye = MC.player.getEyePosition(Frame.partial(MC.player));
    for (Glow.Carried held : Glow.flames(camera)) {
      if (all.size() == MOST_HELD) break;
      boolean soul = held.name().contains("soul");
      if (!soul && COLD.matcher(held.name()).find()) continue;
      Color color = soul ? Color.HELD_SOUL : Color.HELD;
      float strength = (held.level() / 15F) * 0.9F;
      // Your own arm would only get in the way
      float close = held.at().closerThan(eye, 1.6) ? 0.12F : 0.4F;
      strength *= outshone(BlockPos.containing(held.at())) * flicker(held.id());
      Vector4f spot = pack(held.at().subtract(camera), color, strength);
      all.add(new Shining(spot, held.id(), close));
    }
    // If there's no room for all of them, the ones that are nearly gone have to wait
    GLOW.entrySet()
      .stream()
      .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
      .limit(most() - all.size())
      .forEach(next -> {
        Lamp lamp = next.getKey();
        Vec3 at = lamp.flame.subtract(camera);
        float strength = next.getValue() * 0.99F;
        strength *= outshone(lamp.pos) * flicker(lamp);
        Vector4f spot = pack(at, lamp.color, strength);
        all.add(new Shining(spot, lamp, lamp.whole ? 0.9F : 0.4F));
      });
    return all;
  }

  /** The color sits in front of the point, the strength behind it */
  private static Vector4f pack(Vec3 at, Color color, float strength) {
    float packed = color.ordinal() + strength;
    return new Vector4f((float) at.x, (float) at.y, (float) at.z, packed);
  }

  /** No flame ever stands still */
  private static float flicker(Object id) {
    int own = id.hashCode() % 1000;
    return 0.93F + 0.07F * (float) WIND.getValue(Frame.clock * 3, own);
  }

  /** By day nobody sees a torch outside, but in a cave it's as bright as ever */
  private static float outshone(BlockPos pos) {
    float sky = MC.level.getBrightness(LightLayer.SKY, pos) / 15F;
    return Mth.lerp(sky * sky, 1, Mood.get("Lamps")[0]);
  }

  /** Four to a matrix */
  static Matrix4f pack(List<Shining> all, int from) {
    Matrix4f packed = new Matrix4f().zero();
    for (int i = from; i < Math.min(all.size(), from + 4); i++) {
      packed.setColumn(i - from, all.get(i).packed);
    }
    return packed;
  }
}
