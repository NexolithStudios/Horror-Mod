package com.nexolith.leftthegame.fake;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.util.ExtraCodecs;
import org.apache.commons.lang3.StringUtils;

/** Someone who "plays" in this world */
public final class FakePerson {

  public static final Codec<FakePerson> CODEC = RecordCodecBuilder.create(it ->
    it
      .group(
        ExtraCodecs.GAME_PROFILE.fieldOf("profile").forGetter(p -> p.profile),
        Codec.INT.fieldOf("ping").forGetter(p -> p.ping),
        Codec.BOOL.fieldOf("online").forGetter(p -> p.online),
        Codec.BOOL.fieldOf("dead").forGetter(p -> p.dead)
      )
      .apply(it, FakePerson::new)
  );

  public final GameProfile profile;
  public final int ping;
  public boolean online;
  public boolean dead;
  /** Only while they're online */
  public FakePlayer body;
  /** How long they stare at the death screen */
  int waits;
  /** Some come over all the time, others keep to themselves */
  final int shy;
  /** How long nobody has been near them */
  int away;
  /** What they're about to send, and how long that takes */
  final Deque<String> lines = new ArrayDeque<>();
  private int typing;
  private int bored = 1200;

  private FakePerson(
    GameProfile profile,
    int ping,
    boolean online,
    boolean dead
  ) {
    this.profile = profile;
    this.ping = ping;
    this.online = online && !dead;
    this.dead = dead;
    shy = 3 + Math.floorMod(profile.getId().hashCode(), 6);
  }

  public FakePerson(GameProfile profile) {
    this(profile, ThreadLocalRandom.current().nextInt(25, 250), false, false);
  }

  public String name() {
    return profile.getName();
  }

  /** Reads and thinks for a second or two, then types */
  void type(String line) {
    if (lines.size() > 2) return;
    lines.add(line);
    if (lines.size() == 1) typing =
      body.getRandom().nextInt(15, 45) + time(line);
  }

  /** Everyone writes a bit differently */
  String habit(String line) {
    return switch (shy % 3) {
      case 0 -> StringUtils.capitalize(line);
      case 1 -> line.replaceAll("\\byou\\b", "u").replaceAll("\\bare\\b", "r");
      default -> line;
    };
  }

  private static int time(String line) {
    return line.length() * 3;
  }

  /** You can't walk with the chat open */
  boolean typing() {
    return !lines.isEmpty() && typing < time(lines.peek());
  }

  void tick() {
    if (waits == 0 && !lines.isEmpty() && --typing < 0) {
      Chat.send(this, lines.poll());
      if (!lines.isEmpty()) typing = 10 + time(lines.peek());
    }
    if (--bored < 0) {
      bored = body.getRandom().nextInt(2400, 7200);
      Chat.smallTalk(this);
    }
    if (waits == 0 || --waits > 0) return;
    if (dead) FakePeople.leave(body.server, this);
    else body.respawn();
  }
}
