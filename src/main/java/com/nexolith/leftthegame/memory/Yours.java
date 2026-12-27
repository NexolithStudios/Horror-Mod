package com.nexolith.leftthegame.memory;

import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.fake.body.Body;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/** Things you mined, hunted or lost. Friends leave them on the ground */
public final class Yours {

  private static final String MARK = LeftTheGame.MOD_ID + ":yours";

  /** What someone real broke in this tick, or what blew up at their place */
  private static final List<BlockPos> broken = new ArrayList<>();
  private static long when = -1;

  public static void onDig(BlockEvent.BreakEvent event) {
    Entity who = event.getPlayer();
    if (real(who)) breaks(who.level(), event.getPos());
  }

  /** Nobody helps themselves after a creeper was at your house */
  public static void onBlast(ExplosionEvent.Detonate event) {
    if (!(event.getLevel() instanceof ServerLevel level)) return;
    for (BlockPos pos : event.getAffectedBlocks()) {
      if (Built.near(level, pos)) breaks(level, pos);
    }
  }

  private static void breaks(Level level, BlockPos pos) {
    long now = level.getGameTime();
    if (now != when) broken.clear();
    when = now;
    broken.add(pos.immutable());
  }

  /** What was in a chest comes out in the same tick */
  public static void onSpill(EntityJoinLevelEvent event) {
    if (
      event.getEntity() instanceof ItemEntity item &&
      !event.getLevel().isClientSide() &&
      event.getLevel().getGameTime() == when &&
      !item.getPersistentData().contains(MARK) &&
      broken
        .stream()
        .anyMatch(pos -> pos.closerToCenterThan(item.position(), 2.5))
    ) {
      mark(List.of(item), true);
    }
  }

  public static void onBreak(BlockDropsEvent event) {
    if (real(event.getBreaker())) mark(event.getDrops(), true);
  }

  public static void onDeath(LivingDropsEvent event) {
    Entity dead = event.getEntity();
    // A friend's things stay theirs, no matter who did it
    if (dead instanceof Body) {
      mark(event.getDrops(), false);
    } else if (real(dead) || real(event.getSource().getEntity())) {
      mark(event.getDrops(), true);
    }
  }

  public static void onPickup(ItemEntityPickupEvent.Pre event) {
    if (event.getPlayer() instanceof Body && is(event.getItemEntity())) {
      event.setCanPickup(TriState.FALSE);
    }
  }

  public static boolean is(ItemEntity item) {
    return item.getPersistentData().getBoolean(MARK);
  }

  /** What a friend lost when they died */
  public static boolean theirs(ItemEntity item) {
    var data = item.getPersistentData();
    return data.contains(MARK) && !data.getBoolean(MARK);
  }

  private static void mark(Collection<ItemEntity> items, boolean yours) {
    for (ItemEntity item : items) {
      item.getPersistentData().putBoolean(MARK, yours);
    }
  }

  private static boolean real(@Nullable Entity who) {
    return who instanceof ServerPlayer && !(who instanceof Body);
  }
}
