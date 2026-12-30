package com.nexolith.leftthegame.memory;

import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.entity.Visits;
import com.nexolith.leftthegame.fake.FakePerson;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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
  /** Every block a real player placed, so no fake ever breaks one */
  public final LongSet built = new LongOpenHashSet();
  /** The last things everyone typed, real or not */
  private final List<Said> said = new ArrayList<>();
  /** Not saved, so he never gets stuck halfway through one */
  public final Visits visits = new Visits();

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
    memory.built.addAll(LongList.of(tag.getLongArray("built")));
    Said.CODEC.listOf()
      .parse(NbtOps.INSTANCE, tag.getList("said", Tag.TAG_COMPOUND))
      .ifSuccess(memory.said::addAll);
    return memory;
  }

  @Override
  public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
    tag.put("people", write(people));
    tag.put("ready", write(ready));
    tag.putLongArray("built", built.toLongArray());
    tag.put(
      "said",
      Said.CODEC.listOf().encodeStart(NbtOps.INSTANCE, said).getOrThrow()
    );
    return tag;
  }

  public void remember(ServerPlayer who, String text) {
    if (text.length() < 3 || text.length() > 60) return;
    said.add(new Said(who.getUUID(), day(who.server), text));
    if (said.size() > 500) said.removeFirst();
    setDirty();
  }

  /** What real players typed two days ago or longer */
  public List<Said> old(MinecraftServer server) {
    var fakes = people
      .stream()
      .map(person -> person.profile.getId())
      .toList();
    return said
      .stream()
      .filter(
        line -> line.day() < day(server) - 1 && !fakes.contains(line.who())
      )
      .toList();
  }

  private static long day(MinecraftServer server) {
    return server.overworld().getDayTime() / 24000;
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
