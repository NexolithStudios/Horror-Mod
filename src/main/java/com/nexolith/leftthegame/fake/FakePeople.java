package com.nexolith.leftthegame.fake;

import com.nexolith.leftthegame.Look;
import com.nexolith.leftthegame.memory.WorldMemory;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Joining, dying and leaving */
public final class FakePeople {

  /** One for each part the Collector takes before it wants yours */
  public static final int REGULARS = 5;

  public static List<FakePerson> online(MinecraftServer server) {
    return WorldMemory.get(server)
      .people.stream()
      .filter(person -> person.online)
      .toList();
  }

  /** A new face until there are five, then someone who's been here before */
  public static Optional<FakePerson> join(MinecraftServer server) {
    WorldMemory memory = WorldMemory.get(server);
    FakePerson person;
    if (memory.people.size() < REGULARS) {
      person = ProfilePool.take(server);
      memory.people.add(person);
    } else {
      List<FakePerson> away = memory.people
        .stream()
        .filter(p -> !p.online && !p.dead)
        .toList();
      if (away.isEmpty()) return Optional.empty();
      person = Util.getRandom(away, server.overworld().getRandom());
    }
    person.online = true;
    memory.setDirty();
    server.getPlayerList().broadcastAll(TabList.add(List.of(person)));
    yellow(server, "multiplayer.player.joined", person);
    return Optional.of(person);
  }

  /** The message first, then they sit on the death screen a bit and leave */
  public static void die(MinecraftServer server, FakePerson person) {
    if (person.dead) return;
    person.dead = true;
    person.leaveIn = server.overworld().getRandom().nextInt(60, 160);
    WorldMemory.get(server).setDirty();
    PacketDistributor.sendToAllPlayers(Look.of(server));
    say(
      server,
      Component.translatable("death.attack.generic", person.displayName())
    );
  }

  public static void leave(MinecraftServer server, FakePerson person) {
    person.online = false;
    person.leaveIn = 0;
    WorldMemory.get(server).setDirty();
    yellow(server, "multiplayer.player.left", person);
    server.getPlayerList().broadcastAll(TabList.remove(person));
  }

  /** Forgets everyone, for testing */
  public static void reset(MinecraftServer server) {
    for (FakePerson person : online(server)) leave(server, person);
    WorldMemory memory = WorldMemory.get(server);
    memory.people.clear();
    memory.setDirty();
    PacketDistributor.sendToAllPlayers(Look.of(server));
  }

  public static void onTick(ServerTickEvent.Post event) {
    MinecraftServer server = event.getServer();
    ProfilePool.tick(server);
    for (FakePerson person : online(server)) {
      if (person.leaveIn > 0 && --person.leaveIn == 0) leave(server, person);
    }
  }

  /** Real players who join later need to see who's already here */
  public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
    if (event.getEntity() instanceof ServerPlayer player) {
      player.connection.send(TabList.add(online(player.server)));
      PacketDistributor.sendToPlayer(player, Look.of(player.server));
    }
  }

  private static void yellow(
    MinecraftServer server,
    String key,
    FakePerson person
  ) {
    say(
      server,
      Component.translatable(key, person.displayName()).withStyle(
        ChatFormatting.YELLOW
      )
    );
  }

  private static void say(MinecraftServer server, Component line) {
    server.getPlayerList().broadcastSystemMessage(line, false);
  }
}
