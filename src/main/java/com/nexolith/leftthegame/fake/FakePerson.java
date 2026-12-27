package com.nexolith.leftthegame.fake;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.mind.Notes;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import javax.annotation.Nullable;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.LivingEntity;

/** Someone who "plays" in this world */
public final class FakePerson {

  public static final Codec<FakePerson> CODEC = RecordCodecBuilder.create(it ->
    it
      .group(
        ExtraCodecs.GAME_PROFILE.fieldOf("profile").forGetter(p -> p.profile),
        Codec.INT.fieldOf("ping").forGetter(p -> p.ping),
        Codec.BOOL.fieldOf("online").forGetter(p -> p.online),
        Codec.BOOL.fieldOf("dead").forGetter(p -> p.dead),
        Codec.INT.optionalFieldOf("left", 0).forGetter(p -> p.left),
        Notes.CODEC.optionalFieldOf("notes")
          .forGetter(p -> Optional.of(p.notes))
      )
      .apply(it, FakePerson::new)
  );

  public final GameProfile profile;
  public final int ping;
  public boolean online;
  public boolean dead;
  /** Ticks until they leave, or come back if they're away */
  int left;
  public final Notes notes;
  /** Null while they're not here */
  @Nullable
  public Body body;
  /** Already said hi since they joined */
  public boolean greeted;
  /** Said goodbye already */
  boolean leaving;
  /** Ticks left on the death screen, and what they'll say about it */
  int deathScreen;
  String diedOf = "died";
  /** Died again before they got back there */
  boolean unlucky;
  /** Until when they stay out of the water if they can */
  private long wary;

  private FakePerson(
    GameProfile profile,
    int ping,
    boolean online,
    boolean dead,
    int left,
    Optional<Notes> notes
  ) {
    this.profile = profile;
    this.ping = ping;
    this.online = online && !dead;
    this.dead = dead;
    this.left = left;
    this.notes = notes.orElseGet(Notes::new);
  }

  public FakePerson(GameProfile profile) {
    this(
      profile,
      ThreadLocalRandom.current().nextInt(25, 250),
      false,
      false,
      0,
      Optional.empty()
    );
  }

  public String name() {
    return profile.getName();
  }

  /** Nobody goes for a swim right after something in there got them */
  public void avoid(@Nullable LivingEntity who) {
    if (who == null || !who.isInWater()) return;
    wary = who.level().getGameTime() + 12000;
  }

  public boolean wary() {
    return body != null && body.level().getGameTime() < wary;
  }
}
