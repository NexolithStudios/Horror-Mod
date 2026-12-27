package com.nexolith.leftthegame.fake.body;

import java.util.UUID;
import net.minecraft.util.RandomSource;

/**
 * How someone plays, always the same for the same person. The ranges come
 * from recordings of real players.
 */
public record Habits(
  /** Above 1 turns slower than most */
  float turning,
  /** Ticks until they react to something */
  int reaction,
  /** Degrees off that they don't bother to correct */
  float slack,
  /** Where they look while walking, in degrees below the horizon */
  float lowered,
  /** Chance per second to jump while running */
  float hops,
  /** Chance per second to look around while walking */
  float glances,
  /** 0 just started playing, 1 knows everything */
  float skill,
  boolean leftHanded,
  /** Hits back instead of running away */
  boolean fearless,
  /** How far from home they feel comfortable, in blocks */
  float roam
) {
  public static Habits of(UUID id) {
    RandomSource random = RandomSource.create(
      id.getMostSignificantBits() ^ id.getLeastSignificantBits()
    );
    float skill = random.nextFloat();
    return new Habits(
      between(random, 0.75F, 1.3F),
      4 + random.nextInt(5) - Math.round(2 * skill),
      between(random, 4, 11),
      between(random, -3, 15),
      random.nextFloat() < 0.4F ? 0 : between(random, 0.2F, 0.9F),
      random.nextFloat() < 0.3F ? 0.03F : between(random, 0.08F, 0.2F),
      skill,
      random.nextFloat() < 0.1F,
      random.nextFloat() < 0.35F + 0.3F * skill,
      80 + 200 * random.nextFloat() * random.nextFloat()
    );
  }

  private static float between(RandomSource random, float from, float to) {
    return from + (to - from) * random.nextFloat();
  }
}
