package com.nexolith.horror;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class HorrorConfig {

  private static final ModConfigSpec.Builder COMMON =
    new ModConfigSpec.Builder();
  private static final ModConfigSpec.Builder CLIENT =
    new ModConfigSpec.Builder();

  public static final ModConfigSpec.DoubleValue EVENT_FREQUENTCY =
    COMMON.comment(
      "How often things happen (2 = twice as often, 0 = never)"
    ).defineInRange("eventFrequency", 1.0, 0, 10);
  public static final ModConfigSpec.IntValue GRACE_MINUTES = COMMON.comment(
    "Minutes before anything happens can happen to a new player"
  ).defineInRange("graceMinutes", 15, 0, 600);

  public static final ModConfigSpec.DoubleValue SCARE_VOLUME = CLIENT.comment(
    "Volumn of this mod's sounds"
  ).defineInRange("scareVolumn", 1.0, 0, 1);

  public static final ModConfigSpec COMMON_SPEC = COMMON.build();
  public static final ModConfigSpec CLIENT_SPEC = CLIENT.build();
}
