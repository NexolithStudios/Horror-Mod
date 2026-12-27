package com.nexolith.leftthegame.fake.mind;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;

/** What someone still knows the next time they join */
public final class Notes {

  public static final Codec<Notes> CODEC = RecordCodecBuilder.create(it ->
    it
      .group(
        Codec.INT.optionalFieldOf("played", 0).forGetter(n -> n.played),
        place("home").forGetter(n -> Optional.ofNullable(n.home)),
        place("table").forGetter(n -> Optional.ofNullable(n.table)),
        place("furnace").forGetter(n -> Optional.ofNullable(n.furnace)),
        place("bed").forGetter(n -> Optional.ofNullable(n.bed)),
        place("lost").forGetter(n -> Optional.ofNullable(n.lost)),
        Codec.INT.optionalFieldOf("worth", 0).forGetter(n -> n.worth),
        Codec.LONG.optionalFieldOf("died", -1L).forGetter(n -> n.died),
        Codec.LONG.optionalFieldOf("ready", 0L).forGetter(n -> n.ready),
        Codec.STRING.listOf()
          .optionalFieldOf("told", List.of())
          .forGetter(n -> List.copyOf(n.told))
      )
      .apply(it, Notes::new)
  );

  private static MapCodec<Optional<BlockPos>> place(String name) {
    return BlockPos.CODEC.optionalFieldOf(name);
  }

  /** Ticks they spent in this world */
  public int played;

  /** They never go too far from here */
  @Nullable
  public BlockPos home;

  @Nullable
  public BlockPos table;

  @Nullable
  public BlockPos furnace;

  @Nullable
  public BlockPos bed;

  /** Where they died and all their things are */
  @Nullable
  public BlockPos lost;

  /** How much of it is still there */
  public int worth;

  /** The day of their last death */
  public long died = -1;

  /** When the things in the furnace are done, 0 if it's empty */
  public long ready;

  /** News they only tell once */
  public final Set<String> told = new HashSet<>();

  public Notes() {}

  private Notes(
    int played,
    Optional<BlockPos> home,
    Optional<BlockPos> table,
    Optional<BlockPos> furnace,
    Optional<BlockPos> bed,
    Optional<BlockPos> lost,
    int worth,
    long died,
    long ready,
    List<String> told
  ) {
    this.played = played;
    this.home = home.orElse(null);
    this.table = table.orElse(null);
    this.furnace = furnace.orElse(null);
    this.bed = bed.orElse(null);
    this.lost = lost.orElse(null);
    this.worth = worth;
    this.died = died;
    this.ready = ready;
    this.told.addAll(told);
  }
}
