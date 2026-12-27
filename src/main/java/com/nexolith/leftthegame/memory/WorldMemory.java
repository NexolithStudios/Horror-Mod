package com.nexolith.leftthegame.memory;

import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.fake.FakePerson;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Everything the mod remembers about this world, saved with it */
public final class WorldMemory extends SavedData {

  private static final Factory<WorldMemory> FACTORY = new Factory<>(
    WorldMemory::new,
    WorldMemory::load
  );

  /** Everyone who has ever joined, dead ones included */
  public final List<FakePerson> people = new ArrayList<>();
  /** Looked up already, waiting for their first join */
  public final List<FakePerson> ready = new ArrayList<>();
  /** Ticks with someone real in the world, and the day time at the start */
  public int played;
  public long began;
  /** Day time when the first friend showed up, and ticks played by then */
  public long firstJoin;
  public int firstPlayed;
  /** Ticks until someone may join again, not saved */
  public int quiet;
  public int strangers;

  public static WorldMemory get(MinecraftServer server) {
    return server
      .overworld()
      .getDataStorage()
      .computeIfAbsent(FACTORY, LeftTheGame.MOD_ID);
  }

  private static WorldMemory load(
    CompoundTag tag,
    HolderLookup.Provider registries
  ) {
    WorldMemory memory = new WorldMemory();
    memory.people.addAll(read(tag.get("people")));
    memory.ready.addAll(read(tag.get("ready")));
    memory.played = tag.getInt("played");
    memory.began = tag.getLong("began");
    memory.firstJoin = tag.getLong("first_join");
    memory.firstPlayed = tag.getInt("first_played");
    return memory;
  }

  @Override
  public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
    tag.put("people", write(people));
    tag.put("ready", write(ready));
    tag.putInt("played", played);
    tag.putLong("began", began);
    tag.putLong("first_join", firstJoin);
    tag.putInt("first_played", firstPlayed);
    return tag;
  }

  private static List<FakePerson> read(Tag tag) {
    return FakePerson.CODEC.listOf()
      .parse(NbtOps.INSTANCE, tag)
      .resultOrPartial(LeftTheGame.LOGGER::error)
      .orElse(List.of());
  }

  private static Tag write(List<FakePerson> list) {
    return FakePerson.CODEC.listOf()
      .encodeStart(NbtOps.INSTANCE, list)
      .getOrThrow();
  }
}
