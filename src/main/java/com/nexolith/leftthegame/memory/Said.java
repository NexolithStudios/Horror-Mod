package com.nexolith.leftthegame.memory;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/** Something someone typed, and on which day */
public record Said(UUID who, long day, String text) {
  static final Codec<Said> CODEC = RecordCodecBuilder.create(it ->
    it
      .group(
        UUIDUtil.CODEC.fieldOf("who").forGetter(Said::who),
        Codec.LONG.fieldOf("day").forGetter(Said::day),
        Codec.STRING.fieldOf("text").forGetter(Said::text)
      )
      .apply(it, Said::new)
  );
}
