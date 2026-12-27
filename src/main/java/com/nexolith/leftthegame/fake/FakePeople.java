package com.nexolith.leftthegame.fake;

import com.mojang.authlib.GameProfile;
import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.Look;
import com.nexolith.leftthegame.fake.body.Bag;
import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.memory.WorldMemory;
import com.nexolith.leftthegame.memory.Yours;
import java.util.List;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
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
    if (memory.people.size() < REGULARS) {
      FakePerson person = newPerson(server);
      return join(server, person) ? Optional.of(person) : Optional.empty();
    }
    List<FakePerson> away = memory.people
      .stream()
      .filter(p -> !p.online && !p.dead)
      .toList();
    if (away.isEmpty()) return Optional.empty();
    var random = server.overworld().getRandom();
    FakePerson person = Util.getRandom(away, random);
    return join(server, person) ? Optional.of(person) : Optional.empty();
  }

  static FakePerson newPerson(MinecraftServer server) {
    WorldMemory memory = WorldMemory.get(server);
    if (memory.people.isEmpty()) {
      memory.firstJoin = server.overworld().getDayTime();
      memory.firstPlayed = memory.played;
    }
    FakePerson person = ProfilePool.take(server);
    memory.people.add(person);
    memory.setDirty();
    return person;
  }

  static boolean join(MinecraftServer server, FakePerson person) {
    // The game would take them for the real one
    if (taken(server, person.name())) return false;
    boolean before = person.notes.played > 0;
    person.greeted = false;
    person.left = Schedule.stay(server.overworld().getRandom());
    if (!enter(server, person)) return false;
    person.body.mind.talk.say(before ? "join" : "first_join");
    return true;
  }

  /** Another mod may trip over them, and that must not end the world */
  private static boolean enter(MinecraftServer server, FakePerson person) {
    person.online = true;
    try {
      person.body = Body.join(server, person);
      // Still on the death screen when the world closed
      if (person.body.isDeadOrDying()) person.deathScreen = 40;
    } catch (RuntimeException error) {
      LeftTheGame.LOGGER.error("{} can't join", person.name(), error);
      person.online = false;
      person.left = Schedule.away(server.overworld().getRandom());
      var list = server.getPlayerList();
      ServerPlayer half = list.getPlayer(person.profile.getId());
      if (half != null) list.remove(half);
    }
    WorldMemory.get(server).setDirty();
    return person.online;
  }

  /** Someone real has this name, or it's the owner's */
  static boolean taken(MinecraftServer server, String name) {
    return (
      server.isSingleplayerOwner(new GameProfile(Util.NIL_UUID, name)) ||
      server.getPlayerList().getPlayerByName(name) != null
    );
  }

  /** For good: they fall over, look at the death screen a bit and leave */
  public static void die(MinecraftServer server, FakePerson person) {
    if (person.dead || person.body == null) return;
    person.dead = true;
    WorldMemory.get(server).setDirty();
    Body body = person.body;
    if (body.isDeadOrDying()) return;
    body.setHealth(0);
    body.die(body.damageSources().generic());
  }

  public static void leave(MinecraftServer server, FakePerson person) {
    leave(
      server,
      person,
      new DisconnectionDetails(
        Component.translatable("multiplayer.disconnect.generic")
      )
    );
  }

  /** The game writes the yellow line and saves what they carry */
  private static void leave(
    MinecraftServer server,
    FakePerson person,
    DisconnectionDetails why
  ) {
    var random = server.overworld().getRandom();
    WorldMemory memory = WorldMemory.get(server);
    person.online = false;
    person.leaving = false;
    person.left = Schedule.away(random);
    memory.quiet = Schedule.quiet(random);
    memory.setDirty();
    if (person.body != null) person.body.connection.onDisconnect(why);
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
    Schedule.tick(server);
    for (FakePerson person : online(server)) {
      Body body = person.body;
      if (body == null) continue;
      body.holdLand();
      if (body.quitting != null) {
        leave(server, person, body.quitting);
      } else if (body.isDeadOrDying()) {
        deathScreen(server, person);
      }
    }
  }

  /** Two to six seconds, most people click right away */
  private static void deathScreen(MinecraftServer server, FakePerson person) {
    if (person.deathScreen == 0) {
      writeDown(person);
      person.deathScreen = person.body.getRandom().nextInt(40, 130);
      return;
    }
    if (--person.deathScreen > 0) return;
    if (person.dead) {
      leave(server, person);
      return;
    }
    if (server.isHardcore()) {
      // Out for good, someone else will hear about this world
      leave(server, person);
      WorldMemory memory = WorldMemory.get(server);
      memory.people.remove(person);
      memory.strangers = Schedule.strangers(server.overworld().getRandom());
      return;
    }
    Body body = (Body) server
      .getPlayerList()
      .respawn(person.body, false, Entity.RemovalReason.KILLED);
    body.connection.player = body;
    person.body = body;
    if (body.getRandom().nextFloat() < 0.7F) body.mind.talk.say(person.diedOf);
  }

  /** Where they died and of what, so they can go back for their things */
  private static void writeDown(FakePerson person) {
    Body body = person.body;
    var notes = person.notes;
    BlockPos here = body.blockPosition();
    int worth = dropped(body);
    boolean more = worth > 1 && worth >= notes.worth;
    if (notes.lost != null && notes.lost.closerThan(here, 32)) {
      // Nobody goes back to the same place a third time
      notes.lost = null;
    } else if (notes.lost == null || more || person.unlucky) {
      notes.lost = worth > 1 ? here : null;
      notes.worth = worth;
      person.unlucky = false;
    } else {
      // The better things still lie where they were, so one more try
      person.unlucky = true;
    }
    notes.died = body.level().getDayTime() / 24000;
    person.avoid(body.getLastHurtByMob());
    boolean things = notes.lost != null && body.getRandom().nextInt(4) == 0;
    person.diedOf = things ? "died_things" : topic(body);
  }

  /** How many of their things lie there, nobody goes back for some dirt */
  private static int dropped(Body body) {
    var level = body.level();
    boolean keeps = level
      .getGameRules()
      .getBoolean(GameRules.RULE_KEEPINVENTORY);
    if (keeps) return 0;
    int count = 0;
    var around = body.getBoundingBox().inflate(3);
    for (ItemEntity item : level.getEntitiesOfClass(
      ItemEntity.class,
      around
    )) {
      if (Yours.theirs(item) && !Bag.worthless(item.getItem())) count++;
    }
    return count;
  }

  /** What there is to say about it */
  private static String topic(Body body) {
    DamageSource source = body.getLastDamageSource();
    if (source == null) return "died";
    if (source.is(DamageTypeTags.IS_FALL)) return "died_fall";
    if (source.getEntity() instanceof ServerPlayer) return "killed";
    if (source.getEntity() instanceof Creeper) return "died_creeper";
    boolean dark = body.serverLevel().isNight();
    return source.getEntity() instanceof Enemy && dark ? "died_night" : "died";
  }

  /** Whoever was here when the world closed never left */
  public static void onStart(ServerStartedEvent event) {
    MinecraftServer server = event.getServer();
    for (FakePerson person : online(server)) {
      if (taken(server, person.name())) {
        person.online = false;
      } else {
        enter(server, person);
      }
    }
  }

  /** Quietly, they're still here when the world opens again */
  public static void onStop(ServerStoppingEvent event) {
    MinecraftServer server = event.getServer();
    for (FakePerson person : online(server)) {
      Body body = person.body;
      person.body = null;
      // The game may have been faster
      var list = server.getPlayerList();
      if (body != null && list.getPlayer(body.getUUID()) == body) {
        list.remove(body);
      }
    }
  }

  public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
    if (
      event.getEntity() instanceof ServerPlayer player &&
      !(player instanceof Body)
    ) {
      PacketDistributor.sendToPlayer(player, Look.of(player.server));
      // They never left, so for them it's you who just joined
      for (FakePerson person : online(player.server)) {
        if (person.body == null) continue;
        person.body.mind.talk.maybe("welcome", 0.6F);
      }
    }
  }
}
