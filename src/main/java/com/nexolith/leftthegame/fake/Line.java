package com.nexolith.leftthegame.fake;

import com.nexolith.leftthegame.LeftTheGame;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A chat message. Minecraft's own ones would get a grey bar, because nobody signed them */
public record Line(Component text) implements CustomPacketPayload {
  public static final Type<Line> TYPE = new Type<>(LeftTheGame.id("line"));
  public static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC =
    StreamCodec.composite(
      ComponentSerialization.TRUSTED_STREAM_CODEC,
      Line::text,
      Line::new
    );

  @Override
  public Type<Line> type() {
    return TYPE;
  }
}
