package com.nexolith.leftthegame;

import com.nexolith.leftthegame.client.LeftTheGameClient;
import com.nexolith.leftthegame.fake.FakePeople;
import com.nexolith.leftthegame.fake.Line;
import com.nexolith.leftthegame.memory.WorldMemory;
import it.unimi.dsi.fastutil.HashCommon;
import java.util.Locale;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** How wrong the world looks. The server decides, so everyone sees the same sky */
public record Look(
  int dead,
  Night night,
  float fog
) implements CustomPacketPayload {
  /** Each one is a file in assets/leftthegame/looks */
  public enum Night {
    COLD_MOON,
    DEAD_CLEAR,
    SHROUD,
    RED_MOON;

    public final String file = name().toLowerCase(Locale.ROOT);
  }

  public static final Type<Look> TYPE = new Type<>(LeftTheGame.id("look"));
  private static final StreamCodec<FriendlyByteBuf, Look> CODEC =
    StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      Look::dead,
      NeoForgeStreamCodecs.enumCodec(Night.class),
      Look::night,
      ByteBufCodecs.FLOAT,
      Look::fog,
      Look::new
    );

  /** As long as the server hasn't said anything */
  public static final Look NONE = new Look(0, Night.COLD_MOON, 0);
  /** The last one this game was sent */
  public static Look current = NONE;
  /** Set by /ltg look */
  public static Look forced;
  private static Look sent;

  public static void register(RegisterPayloadHandlersEvent event) {
    event
      .registrar("3")
      .playToClient(TYPE, CODEC, (look, context) -> current = look)
      .playToClient(Line.TYPE, Line.CODEC, (line, context) ->
        LeftTheGameClient.show(line.text())
      )
      .playToClient(
        Omen.TYPE,
        Omen.CODEC,
        (omen, context) -> Omen.asked = omen.kind()
      );
  }

  public static void onStart(ServerAboutToStartEvent event) {
    forced = sent = null;
  }

  public static void onTick(ServerTickEvent.Post event) {
    MinecraftServer server = event.getServer();
    if (server.getTickCount() % 20 != 0) return;
    Look now = of(server);
    if (!now.equals(sent)) PacketDistributor.sendToAllPlayers(now);
    sent = now;
  }

  /** Worse with every friend who died, and a little different every night */
  public static Look of(MinecraftServer server) {
    if (forced != null) return forced;
    int dead = (int) WorldMemory.get(server)
      .people.stream()
      .filter(person -> person.dead)
      .count();
    ServerLevel world = server.overworld();
    // A night only ends at noon, or its fog would be gone the moment the sun comes up
    long day = (world.getDayTime() - 6000) / 24000;
    // The same dice every time you ask about the same night
    long seed = HashCommon.mix(world.getSeed() + day);
    RandomSource dice = RandomSource.create(seed);
    float one = dice.nextFloat();
    float two = dice.nextFloat();
    boolean shroud = dead > 1 && one < 0.05F + 0.1F * dead;
    boolean fog = day > 0 && two < 0.12F + 0.05F * dead;
    Night night = day % 2 == 0 ? Night.COLD_MOON : Night.DEAD_CLEAR;
    if (shroud) night = Night.SHROUD;
    if (dead >= FakePeople.REGULARS) night = Night.RED_MOON;
    return new Look(dead, night, fog ? late(world) : 0);
  }

  /** Thick fog rolls in with the evening and leaves with the sun */
  private static float late(ServerLevel world) {
    float height = Mth.cos(world.getSunAngle(1));
    float part = Mth.clamp((0.35F - height) / 0.4F, 0, 1);
    // In steps, or everyone would hear about it every second
    return Math.round(Mth.smoothstep(part) * 20) / 20F;
  }

  @Override
  public Type<Look> type() {
    return TYPE;
  }
}
