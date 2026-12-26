package com.nexolith.leftthegame;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** Something far away that shouldn't be there. They show up by themselves, or when the server says so */
public record Omen(Kind kind) implements CustomPacketPayload {
  public enum Kind {
    /** Something huge stands in front of the stars, until you look away */
    HOLE,
    /** Far too far away to hear it */
    LIGHTNING,
    /** The same, but he stands in front of it */
    HIM,
  }

  public static final Type<Omen> TYPE = new Type<>(LeftTheGame.id("omen"));
  static final StreamCodec<FriendlyByteBuf, Omen> CODEC =
    NeoForgeStreamCodecs.enumCodec(Kind.class).map(Omen::new, Omen::kind);

  /** The last one this game was sent, until it happens */
  public static Kind asked;

  @Override
  public Type<Omen> type() {
    return TYPE;
  }
}
