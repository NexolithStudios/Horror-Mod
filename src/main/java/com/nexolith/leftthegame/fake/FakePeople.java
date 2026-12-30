package com.nexolith.leftthegame.fake;

import com.nexolith.leftthegame.Look;
import com.nexolith.leftthegame.memory.WorldMemory;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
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
    FakePlayer.join(server, person);
    yellow(server, "multiplayer.player.joined", person);
    Chat.about("welcome", person.body);
    var real = server.overworld().getPlayers(FakePeople::real);
    if (!real.isEmpty()) Chat.say(person, "hello", real.getFirst());
    return Optional.of(person);
  }

  /** The message first, then they sit on the death screen a bit and leave */
  public static void die(MinecraftServer server, FakePerson person) {
    if (person.dead) return;
    person.dead = true;
    WorldMemory.get(server).setDirty();
    person.body.setHealth(0);
    person.body.die(person.body.damageSources().generic());
  }

  public static void leave(MinecraftServer server, FakePerson person) {
    person.online = false;
    person.waits = 0;
    person.lines.clear();
    WorldMemory.get(server).setDirty();
    yellow(server, "multiplayer.player.left", person);
    person.body.disconnect();
    server.getPlayerList().remove(person.body);
    person.body = null;
  }

  /** Forgets everyone, for testing */
  public static void reset(MinecraftServer server) {
    for (FakePerson person : online(server)) leave(server, person);
    WorldMemory memory = WorldMemory.get(server);
    memory.people.clear();
    memory.setDirty();
  }

  public static void onTick(ServerTickEvent.Post event) {
    MinecraftServer server = event.getServer();
    ProfilePool.tick(server);
    for (FakePerson person : online(server)) {
      // They were still online when the world was closed
      if (person.body == null) FakePlayer.join(server, person);
      person.tick();
      if (person.online && server.getTickCount() % 100 == 0) catchUp(person);
    }
  }

  /** Someone who's really playing */
  public static boolean real(Entity who) {
    return (
      who instanceof ServerPlayer you &&
      !(you instanceof FakePlayer) &&
      !you.isSpectator()
    );
  }

  /** When they're too far away or stuck, they turn up again near you, where you don't see it */
  private static void catchUp(FakePerson person) {
    FakePlayer body = person.body;
    ServerLevel level = body.serverLevel();
    List<ServerPlayer> real = level.getPlayers(FakePeople::real);
    boolean fine =
      body.life.lost < 3 &&
      level.isPositionEntityTicking(body.blockPosition()) &&
      real.stream().anyMatch(you -> you.closerThan(body, 128));
    person.away = fine ? 0 : person.away + 1;
    if (
      person.away < 6 || real.isEmpty() || !body.isAlive() || seen(real, body)
    ) return;
    ServerPlayer friend = Util.getRandom(real, level.random);
    Vec3 old = body.position();
    Land.somewhere(level, friend.position(), 30, 50).ifPresent(spot -> {
      body.teleportTo(spot.x, spot.y, spot.z);
      if (seen(real, body)) body.teleportTo(old.x, old.y, old.z);
      else body.life.visit(friend);
    });
  }

  private static boolean seen(List<ServerPlayer> real, FakePlayer body) {
    return real.stream().anyMatch(you -> {
      Vec3 to = body.getEyePosition().subtract(you.getEyePosition());
      boolean looks = you.getLookAngle().dot(to.normalize()) > 0.2;
      return looks && you.hasLineOfSight(body);
    });
  }

  public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
    if (event.getEntity() instanceof FakePlayer) return;
    if (event.getEntity() instanceof ServerPlayer player) {
      PacketDistributor.sendToPlayer(player, Look.of(player.server));
      Chat.about("welcome", player);
    }
  }

  private static void yellow(
    MinecraftServer server,
    String key,
    FakePerson person
  ) {
    say(
      server,
      Component.translatable(key, person.body.getDisplayName()).withStyle(
        ChatFormatting.YELLOW
      )
    );
  }

  private static void say(MinecraftServer server, Component line) {
    server.getPlayerList().broadcastSystemMessage(line, false);
  }
}
