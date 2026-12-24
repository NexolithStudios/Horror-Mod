package com.nexolith.horror.director;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.nexolith.horror.HorrorConfig;
import com.nexolith.horror.HorrorMod;
import java.util.function.Supplier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** What the director knows about one player. */
public class PlayerHorrorData {

  public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
    DeferredRegister.create(
      NeoForgeRegistries.Keys.ATTACHMENT_TYPES,
      HorrorMod.MOD_ID
    );

  private static final Codec<PlayerHorrorData> CODEC =
    RecordCodecBuilder.create(instance ->
      instance
        .group(
          Codec.FLOAT.optionalFieldOf("dread", 0F).forGetter(
            data -> data.dread
          ),
          Codec.INT.optionalFieldOf("cooldown", 0).forGetter(
            data -> data.cooldown
          )
        )
        .apply(instance, PlayerHorrorData::new)
    );

  private static final Supplier<AttachmentType<PlayerHorrorData>> TYPE =
    ATTACHMENTS.register("player", () ->
      AttachmentType.builder(() ->
        new PlayerHorrorData(0, HorrorConfig.GRACE_MINUTES.get() * 60)
      )
        .serialize(CODEC)
        .copyOnDeath()
        .build()
    );

  public float dread; // 0 to 100
  public int cooldown; // seconds until the next event

  private PlayerHorrorData(float dread, int cooldown) {
    this.dread = dread;
    this.cooldown = cooldown;
  }

  public static PlayerHorrorData get(Player player) {
    return player.getData(TYPE);
  }

  public void addDread(float amount) {
    dread = Mth.clamp(dread + amount, 0, 100);
  }
}
