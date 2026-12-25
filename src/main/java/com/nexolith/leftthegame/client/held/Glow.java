package com.nexolith.leftthegame.client.held;

import com.nexolith.leftthegame.Config;
import com.nexolith.leftthegame.client.look.Lamps;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Anything that glows as a block also glows in a hand. Nothing gets placed, only you see it */
public final class Glow {

  private static final Minecraft MC = Minecraft.getInstance();
  /** Light level by block position */
  private static final Long2IntMap LIT = new Long2IntOpenHashMap();
  private static final Set<ChunkPos> FRESH = new HashSet<>();

  /** The light engine asks this about every block. The server's has its own threads */
  public static int at(long pos) {
    return MC.isSameThread() ? LIT.get(pos) : 0;
  }

  public static void onTick(ClientTickEvent.Post event) {
    if (MC.level == null) {
      LIT.clear();
      return;
    }
    Long2IntMap now = new Long2IntOpenHashMap();
    for (Entity entity : MC.level.entitiesForRendering()) {
      long eye = BlockPos.containing(entity.getEyePosition()).asLong();
      for (ItemStack stack : stacks(entity)) {
        int glow = of(entity, stack);
        if (glow > now.get(eye)) now.put(eye, glow);
      }
    }
    // Chunks come with their own light, without ours in it, so then we start over
    if (now.keySet().longStream().anyMatch(Glow::nearFresh)) {
      change(new Long2IntOpenHashMap());
      MC.level.getLightEngine().runLightUpdates();
    }
    FRESH.clear();
    change(now);
  }

  public static void onChunk(ChunkEvent.Load event) {
    if (!(event.getLevel() instanceof ClientLevel level)) return;
    ChunkPos chunk = event.getChunk().getPos();
    // Its own light gets queued right after this event, so get in line behind it
    MC.tell(() -> level.queueLightUpdate(() -> FRESH.add(chunk)));
  }

  private static boolean nearFresh(long pos) {
    ChunkPos chunk = new ChunkPos(BlockPos.of(pos));
    return FRESH.stream().anyMatch(f -> f.getChessboardDistance(chunk) <= 1);
  }

  private static void change(Long2IntMap now) {
    var changed = new LongOpenHashSet(LIT.keySet());
    changed.addAll(now.keySet());
    changed.removeIf(pos -> LIT.get(pos) == now.get(pos));
    LIT.clear();
    LIT.putAll(now);
    var engine = MC.level.getLightEngine();
    changed.forEach(pos -> engine.checkBlock(BlockPos.of(pos)));
  }

  /** For the fog: where every warm light is from the camera, and how bright, closest first */
  public static List<Vector4f> warm(Vec3 camera, float partial) {
    List<Vector4f> warm = new ArrayList<>();
    for (Entity entity : MC.level.entitiesForRendering()) {
      if (entity.distanceToSqr(camera) > 400) continue;
      List<ItemStack> stacks = stacks(entity);
      for (int i = 0; i < stacks.size(); i++) {
        ItemStack stack = stacks.get(i);
        int glow = of(entity, stack);
        if (glow < 10) continue;
        if (Lamps.COLD.matcher(stack.getDescriptionId()).find()) continue;
        Vec3 spot =
          entity instanceof LivingEntity holder
            ? Held.at(holder, stack, i == 0 ? 1 : -1, partial)
            : entity.getEyePosition(partial);
        // A third of what a placed one gets, or you couldn't see their face
        Vector3f at = spot.subtract(camera).toVector3f();
        warm.add(new Vector4f(at, glow / 45F));
      }
    }
    warm.sort(Comparator.comparingDouble(Vector4f::lengthSquared));
    return warm;
  }

  /** What's in the right and left hand, or the dropped item itself */
  private static List<ItemStack> stacks(Entity entity) {
    if (!Config.HELD_LIGHT.get() || entity.isSpectator()) return List.of();
    if (entity instanceof ItemEntity item) return List.of(item.getItem());
    if (!(entity instanceof LivingEntity holder)) return List.of();
    return List.of(
      Held.inArm(holder, HumanoidArm.RIGHT),
      Held.inArm(holder, HumanoidArm.LEFT)
    );
  }

  private static int of(Entity entity, ItemStack stack) {
    return stack.getItem() instanceof BlockItem item
      ? of(entity, item.getBlock().defaultBlockState())
      : 0;
  }

  /** From 0 to 15. Water puts torches out, but not lanterns */
  static int of(Entity entity, BlockState state) {
    boolean torch = state.getBlock() instanceof BaseTorchBlock;
    if (torch && entity.isUnderWater()) return 0;
    return state.getLightEmission(MC.level, BlockPos.ZERO);
  }
}
