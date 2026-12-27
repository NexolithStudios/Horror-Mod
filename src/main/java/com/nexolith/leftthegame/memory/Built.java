package com.nexolith.leftthegame.memory;

import com.mojang.serialization.Codec;
import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.fake.body.Body;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Where you built something, friends don't dig anywhere near it */
public final class Built extends SavedData {

  private static final Factory<Built> FACTORY = new Factory<>(
    Built::new,
    Built::load
  );
  private static final int NEAR = 6;
  /** Where one of these is, somebody lives */
  private static final TagKey<Block> HOME = TagKey.create(
    Registries.BLOCK,
    LeftTheGame.id("home")
  );

  public static final DeferredRegister<AttachmentType<?>> MARKS =
    DeferredRegister.create(
      NeoForgeRegistries.ATTACHMENT_TYPES,
      LeftTheGame.MOD_ID
    );
  /** On every piece of land that was looked at, or is newer than the mod */
  private static final Supplier<AttachmentType<Boolean>> SEEN =
    MARKS.register("seen", () ->
      AttachmentType.builder(() -> true).serialize(Codec.BOOL).build()
    );

  /** Pieces of 16x16x16 blocks, that's exact enough and stays small */
  private final LongOpenHashSet pieces = new LongOpenHashSet();

  private static Built get(ServerLevel level) {
    return level
      .getDataStorage()
      .computeIfAbsent(FACTORY, LeftTheGame.MOD_ID + "_built");
  }

  public static void onPlace(BlockEvent.EntityPlaceEvent event) {
    if (
      event.getEntity() instanceof ServerPlayer player &&
      !(player instanceof Body) &&
      player.level() instanceof ServerLevel level
    ) {
      get(level).add(SectionPos.asLong(event.getPos()));
    }
  }

  /** Friends never ruin a field, however they get into it */
  public static void onTrample(BlockEvent.FarmlandTrampleEvent event) {
    if (event.getEntity() instanceof Body) event.setCanceled(true);
  }

  /** Worlds are often older than the mod, so it looks for houses once */
  public static void onLoad(ChunkEvent.Load event) {
    if (!(event.getLevel() instanceof ServerLevel level)) return;
    ChunkAccess chunk = event.getChunk();
    if (chunk.hasData(SEEN)) return;
    chunk.setData(SEEN, true);
    if (event.isNewChunk()) return;
    ChunkPos pos = chunk.getPos();
    for (int i = 0; i < chunk.getSectionsCount(); i++) {
      if (!chunk.getSection(i).maybeHas(state -> state.is(HOME))) continue;
      int y = chunk.getSectionYFromSectionIndex(i);
      get(level).add(SectionPos.asLong(pos.x, y, pos.z));
    }
  }

  private void add(long piece) {
    if (pieces.add(piece)) setDirty();
  }

  public static boolean near(ServerLevel level, BlockPos pos) {
    LongOpenHashSet pieces = get(level).pieces;
    if (pieces.isEmpty()) return false;
    for (int i = 0; i < 8; i++) {
      int x = pos.getX() + ((i & 1) == 0 ? NEAR : -NEAR);
      int y = pos.getY() + ((i & 2) == 0 ? NEAR : -NEAR);
      int z = pos.getZ() + ((i & 4) == 0 ? NEAR : -NEAR);
      if (pieces.contains(SectionPos.asLong(x >> 4, y >> 4, z >> 4))) {
        return true;
      }
    }
    return false;
  }

  private static Built load(CompoundTag tag, HolderLookup.Provider registries) {
    Built built = new Built();
    for (long piece : tag.getLongArray("pieces")) built.pieces.add(piece);
    return built;
  }

  @Override
  public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
    tag.putLongArray("pieces", pieces.toLongArray());
    return tag;
  }
}
