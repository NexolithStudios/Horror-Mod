package com.nexolith.leftthegame.fake;

import com.nexolith.leftthegame.memory.WorldMemory;
import net.minecraft.world.entity.monster.Creeper;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** What happens around them */
public final class Reactions {

  /** What they dig up or kill is theirs */
  @SubscribeEvent
  static void onDig(BlockDropsEvent event) {
    if (event.getBreaker() instanceof FakePlayer fake) event
      .getDrops()
      .forEach(item -> item.setThrower(fake));
  }

  @SubscribeEvent
  static void onKill(LivingDropsEvent event) {
    if (event.getSource().getEntity() instanceof FakePlayer fake) event
      .getDrops()
      .forEach(item -> item.setThrower(fake));
  }

  /** They don't touch anything else */
  @SubscribeEvent
  static void onPickup(ItemEntityPickupEvent.Pre event) {
    if (
      event.getPlayer() instanceof FakePlayer fake &&
      !fake.wants(event.getItemEntity())
    ) event.setCanPickup(TriState.FALSE);
  }

  @SubscribeEvent
  static void onBuild(BlockEvent.EntityPlaceEvent event) {
    if (!FakePeople.real(event.getEntity())) return;
    WorldMemory memory = WorldMemory.get(event.getEntity().getServer());
    memory.built.add(event.getPos().asLong());
    memory.setDirty();
  }

  /** Or they'd bring creepers to your house */
  @SubscribeEvent
  static void onTarget(LivingChangeTargetEvent event) {
    if (
      event.getEntity() instanceof Creeper &&
      event.getNewAboutToBeSetTarget() instanceof FakePlayer
    ) event.setCanceled(true);
  }
}
