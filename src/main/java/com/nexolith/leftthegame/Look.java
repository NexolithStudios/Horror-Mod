package com.nexolith.leftthegame;

import com.nexolith.leftthegame.fake.FakePeople;
import com.nexolith.leftthegame.memory.WorldMemory;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** How wrong the world looks to a player, both from 0 to 1. The server decides */
public record Look(float strength, float fog) implements CustomPacketPayload {
  public static final Type<Look> TYPE = new Type<>(LeftTheGame.id("look"));
  private static final StreamCodec<ByteBuf, Look> CODEC = StreamCodec.composite(
    ByteBufCodecs.FLOAT,
    Look::strength,
    ByteBufCodecs.FLOAT,
    Look::fog,
    Look::new
  );

  /** The last one this game was sent */
  public static Look current = new Look(0, 0);

  public static void register(RegisterPayloadHandlersEvent event) {
    event
      .registrar("1")
      .playToClient(TYPE, CODEC, (look, context) -> current = look);
  }

  /** One step worse for every regular who died */
  public static Look of(MinecraftServer server) {
    long dead = WorldMemory.get(server)
      .people.stream()
      .filter(person -> person.dead)
      .count();
    return new Look(Math.min(1, dead / (float) FakePeople.REGULARS), 0);
  }

  @Override
  public Type<Look> type() {
    return TYPE;
  }
}
