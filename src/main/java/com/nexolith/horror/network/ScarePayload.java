package com.nexolith.horror.network;

import com.nexolith.horror.HorrorMod;
import com.nexolith.horror.event.HorrorEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** Server to client: play this scare. */
public record ScarePayload(
  HorrorEvent scare,
  BlockPos pos
) implements CustomPacketPayload {
  public static final Type<ScarePayload> TYPE = new Type<>(
    HorrorMod.id("scare")
  );

  public static final StreamCodec<FriendlyByteBuf, ScarePayload> CODEC =
    StreamCodec.composite(
      NeoForgeStreamCodecs.enumCodec(HorrorEvent.class),
      ScarePayload::scare,
      BlockPos.STREAM_CODEC,
      ScarePayload::pos,
      ScarePayload::new
    );

  @Override
  public Type<ScarePayload> type() {
    return TYPE;
  }
}
