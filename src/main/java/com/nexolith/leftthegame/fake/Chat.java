package com.nexolith.leftthegame.fake;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.Look;
import com.nexolith.leftthegame.memory.Said;
import com.nexolith.leftthegame.memory.WorldMemory;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** What they type. Every line is in data/leftthegame/fakes/chat.json, and /reload reads it again */
public final class Chat {

  /** Words that start it, answers, answers for when people have died, and what they do then */
  private record Topic(
    List<String> hear,
    List<String> say,
    List<String> late,
    String then
  ) {
    Topic {
      if (hear == null) hear = List.of();
      if (say == null) say = List.of();
      if (late == null) late = List.of();
      if (then == null) then = "";
    }
  }

  private static final ResourceLocation FILE = LeftTheGame.id(
    "fakes/chat.json"
  );
  private static Map<String, Topic> topics = Map.of();
  private static ResourceManager read;
  private static String last = "";

  @SubscribeEvent
  static void onChat(ServerChatEvent event) {
    heard(event.getPlayer(), event.getRawText());
  }

  @SubscribeEvent
  static void onDeath(LivingDeathEvent event) {
    if (event.getEntity() instanceof ServerPlayer you) about("death", you);
  }

  @SubscribeEvent
  static void onAdvancement(AdvancementEarnEvent event) {
    ServerPlayer you = (ServerPlayer) event.getEntity();
    // Every new recipe is one too, but nobody sees those
    boolean shown = event
      .getAdvancement()
      .value()
      .display()
      .map(it -> it.shouldAnnounceChat())
      .orElse(false);
    if (shown && you.getRandom().nextInt(3) == 0) about("advancement", you);
  }

  @SubscribeEvent
  static void onGift(ItemEntityPickupEvent.Post event) {
    Entity you = event.getItemEntity().getOwner();
    if (event.getPlayer() instanceof FakePlayer fake && FakePeople.real(you)) {
      say(fake.person, "gift", (ServerPlayer) you);
    }
  }

  /** Someone typed something, real or not */
  static void heard(ServerPlayer speaker, String text) {
    MinecraftServer server = speaker.server;
    RandomSource random = speaker.getRandom();
    WorldMemory.get(server).remember(speaker, text);
    boolean fake = speaker instanceof FakePlayer;
    if (fake && random.nextInt(3) > 0) return;

    String words =
      " " + text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "") + " ";
    List<FakePerson> others = new ArrayList<>(others(server, speaker));
    if (others.isEmpty()) return;
    others.sort(
      Comparator.comparingDouble(person -> person.body.distanceToSqr(speaker))
    );
    FakePerson who = others
      .stream()
      .filter(person -> named(words, person))
      .findFirst()
      .orElse(null);
    String topic = topic(server, words);
    // Not everything needs an answer
    if (
      topic == null &&
      who == null &&
      (!text.contains("?") || random.nextBoolean())
    ) return;
    if (topic == null) topic = "what";
    say(who == null ? others.getFirst() : who, topic, speaker);
    if (who == null && others.size() > 1 && random.nextInt(3) == 0) say(
      others.get(1),
      topic,
      speaker
    );
  }

  /** The one with the longest words that fit */
  private static String topic(MinecraftServer server, String words) {
    String best = null;
    int length = 0;
    for (var topic : topics(server).entrySet()) {
      for (String hear : topic.getValue().hear()) {
        if (
          hear.length() <= length || !words.contains(" " + hear + " ")
        ) continue;
        best = topic.getKey();
        length = hear.length();
      }
    }
    return best;
  }

  /** People only type part of a name */
  private static boolean named(String words, FakePerson person) {
    String name = person.name().toLowerCase(Locale.ROOT);
    return Arrays.stream(words.split(" ")).anyMatch(
      word -> word.length() > 3 && name.contains(word)
    );
  }

  /** One of the others says something about that */
  static void about(String topic, ServerPlayer you) {
    List<FakePerson> others = others(you.server, you);
    if (!others.isEmpty()) say(
      Util.getRandom(others, you.getRandom()),
      topic,
      you
    );
  }

  private static List<FakePerson> others(
    MinecraftServer server,
    ServerPlayer you
  ) {
    return FakePeople.online(server)
      .stream()
      .filter(
        person -> person.body != null && person.body != you && !person.dead
      )
      .toList();
  }

  public static void say(FakePerson who, String name, ServerPlayer you) {
    // Ask what they're doing and they tell you
    if (name.equals("doing")) name = who.body.life.job.name();
    Topic topic = topics(you.server).get(name);
    if (topic == null) return;
    RandomSource random = you.getRandom();
    boolean late =
      !topic.late().isEmpty() &&
      random.nextInt(FakePeople.REGULARS) < Look.of(you.server).dead();
    // Never the same thing twice in a row
    List<String> lines = (late ? topic.late() : topic.say())
      .stream()
      .filter(line -> !line.equals(last))
      .toList();
    if (!lines.isEmpty()) {
      last = Util.getRandom(lines, random);
      String line = last
        .replace("{you}", you.getGameProfile().getName())
        .replace("{x}", "" + who.body.getBlockX())
        .replace("{z}", "" + who.body.getBlockZ());
      who.type(who.habit(line));
    }
    if (who.body.isAlive()) who.body.life.asked(topic.then(), you);
  }

  /** Something out of nowhere. Sometimes it's what you typed days ago, word for word */
  static void smallTalk(FakePerson who) {
    RandomSource random = who.body.getRandom();
    MinecraftServer server = who.body.server;
    if (random.nextInt(8) == 0) {
      List<Said> old = WorldMemory.get(server).old(server);
      if (!old.isEmpty()) who.type(Util.getRandom(old, random).text());
    } else {
      String topic = who.body.level().isNight() ? "night" : "idle";
      if (random.nextInt(3) == 0) topic = "doing";
      say(who, topic, who.body);
    }
  }

  /** It looks the same as when you type something */
  static void send(FakePerson who, String text) {
    ServerPlayer body = who.body;
    ChatType.Bound chat = ChatType.bind(ChatType.CHAT, body);
    body.server.logChatMessage(Component.literal(text), chat, null);
    PacketDistributor.sendToAllPlayers(
      new Line(chat.decorate(Component.literal(text)))
    );
    heard(body, text);
  }

  private static Map<String, Topic> topics(MinecraftServer server) {
    ResourceManager files = server.getResourceManager();
    if (files == read) return topics;
    read = files;
    try (Reader file = files.openAsReader(FILE)) {
      topics = new Gson().fromJson(
        file,
        new TypeToken<Map<String, Topic>>() {}
      );
    } catch (IOException | JsonParseException e) {
      LeftTheGame.LOGGER.error("There's a mistake in {}", FILE, e);
    }
    return topics;
  }
}
