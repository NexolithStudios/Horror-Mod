package com.nexolith.leftthegame.entity;

import com.nexolith.leftthegame.LeftTheGame;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {

  public static final DeferredRegister<EntityType<?>> ALL =
    DeferredRegister.create(Registries.ENTITY_TYPE, LeftTheGame.MOD_ID);

  /** Never saved, so he can't get stuck in a world */
  public static final Supplier<EntityType<CollectorEntity>> COLLECTOR =
    ALL.register("collector", () ->
      EntityType.Builder.of(CollectorEntity::new, MobCategory.MISC)
        .sized(1.4F, 5.5F)
        .clientTrackingRange(8)
        .updateInterval(1)
        .noSummon()
        .noSave()
        .build("collector")
    );

  public static void attributes(EntityAttributeCreationEvent event) {
    event.put(COLLECTOR.get(), Mob.createMobAttributes().build());
  }
}
