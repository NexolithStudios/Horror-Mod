package com.nexolith.leftthegame.client.held;

import com.nexolith.leftthegame.Config;
import com.nexolith.leftthegame.client.look.Frame;
import com.nexolith.leftthegame.client.look.Lamps;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Anything that glows as a block also glows in a hand. Nothing gets placed, only you see it */
public final class Glow {

  private static final Minecraft MC = Minecraft.getInstance();
  /** Light level by block position */
  private static final Long2IntMap LIT = new Long2IntOpenHashMap();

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
        // The very brightest light is always white, even at night, so nobody should stand in it
        int glow = Math.min(of(entity, stack), 14);
        if (glow > now.get(eye)) now.put(eye, glow);
      }
    }
    if (now.equals(LIT)) return;
    // The light of new chunks may still wait in line. It has to be in the engine before ours comes,
    // or it wipes ours out again
    MC.level.queueLightUpdate(() -> {
      MC.level.getLightEngine().runLightUpdates();
      change(now);
    });
  }

  /**
   * Chunks come and go together with their light, and the server's has none of ours in it. So ours
   * has to leave first, or bits of it would stay behind next door. One tick later it's back
   */
  public static void onChunk(ChunkEvent event) {
    if (!(event.getLevel() instanceof ClientLevel level)) return;
    ChunkPos chunk = event.getChunk().getPos();
    // The chunk's own light gets in line right after this event
    level.queueLightUpdate(() -> {
      Long2IntMap far = new Long2IntOpenHashMap(LIT);
      far.keySet().removeIf(pos -> near(chunk, pos));
      if (far.size() == LIT.size()) return;
      change(far);
      level.getLightEngine().runLightUpdates();
    });
  }

  private static boolean near(ChunkPos chunk, long pos) {
    return chunk.getChessboardDistance(new ChunkPos(BlockPos.of(pos))) <= 1;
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

  /** A light someone carries around. The id stays the same as long as it's in that hand */
  public record Carried(String id, Vec3 at, int level, boolean soul) {}

  /** Where every flame in a hand is, closest first */
  public static List<Carried> flames(Vec3 camera) {
    List<Carried> flames = new ArrayList<>();
    for (Entity entity : MC.level.entitiesForRendering()) {
      if (entity.distanceToSqr(camera) > 400) continue;
      List<ItemStack> stacks = stacks(entity);
      for (int i = 0; i < stacks.size(); i++) {
        ItemStack stack = stacks.get(i);
        int glow = of(entity, stack);
        if (glow < 10) continue;
        String name = stack.getDescriptionId();
        boolean soul = name.contains("soul");
        if (!soul && Lamps.COLD.matcher(name).find()) continue;
        Vec3 at =
          entity instanceof LivingEntity holder
            ? Held.at(holder, stack, i == 0 ? 1 : -1)
            : entity.getEyePosition(Frame.partial(entity));
        String id = "held " + entity.getId() + " " + i;
        flames.add(new Carried(id, free(entity, at), glow, soul));
      }
    }
    flames.sort(Comparator.comparingDouble(f -> f.at.distanceToSqr(camera)));
    return flames;
  }

  /** Next to a wall your hand is inside of it, and from in there a torch can't light anything */
  private static Vec3 free(Entity holder, Vec3 at) {
    Vec3 eye = holder.getEyePosition(Frame.partial(holder));
    var way = new ClipContext(
      eye,
      at,
      ClipContext.Block.VISUAL,
      ClipContext.Fluid.NONE,
      holder
    );
    var hit = MC.level.clip(way);
    if (hit.getType() == HitResult.Type.MISS) return at;
    return hit.getLocation().lerp(eye, 0.3);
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
