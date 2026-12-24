package com.nexolith.leftthegame.fake;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.EntityType;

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
  /** Ticks until they leave, 0 means they're staying */
  int leaveIn;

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
  }

  public FakePerson(GameProfile profile) {
    this(profile, ThreadLocalRandom.current().nextInt(25, 250), false, false);
  }

  public String name() {
    return profile.getName();
  }

  /** Clickable and hoverable in chat, same as a real player's name */
  public Component displayName() {
    var info = new HoverEvent.EntityTooltipInfo(
      EntityType.PLAYER,
      profile.getId(),
      Component.literal(name())
    );
    var hover = new HoverEvent(HoverEvent.Action.SHOW_ENTITY, info);
    var click = new ClickEvent(
      ClickEvent.Action.SUGGEST_COMMAND,
      "/tell " + name() + " "
    );
    return Component.literal(name()).withStyle(style ->
      style.withClickEvent(click).withHoverEvent(hover).withInsertion(name())
    );
  }
}
