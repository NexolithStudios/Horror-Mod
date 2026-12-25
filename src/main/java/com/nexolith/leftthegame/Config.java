package com.nexolith.leftthegame;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Each player's own settings, also on the Mods screen */
public final class Config {

  private static final ModConfigSpec.Builder BUILDER =
    new ModConfigSpec.Builder();

  public static final ModConfigSpec.BooleanValue SHADERS = BUILDER.define(
    "shaders",
    true
  );

  public static final ModConfigSpec.BooleanValue HELD_LIGHT = BUILDER.define(
    "held_light",
    true
  );

  /** Both in percent */
  public static final ModConfigSpec.IntValue FOG = BUILDER.defineInRange(
    "fog",
    100,
    0,
    200
  );
  public static final ModConfigSpec.IntValue GRAIN = BUILDER.defineInRange(
    "grain",
    100,
    0,
    200
  );

  public static final ModConfigSpec SPEC = BUILDER.build();
}
