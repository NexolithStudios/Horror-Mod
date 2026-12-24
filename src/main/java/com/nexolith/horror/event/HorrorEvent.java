package com.nexolith.horror.event;

import com.nexolith.horror.network.ScarePayload;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.neoforged.neoforge.network.PacketDistributor;

/** Everything the director can do to a player. */
public enum HorrorEvent {
  FOOTSTEPS(0, player -> Optional.of(player.blockPosition())),
  KNOCK(10, HorrorEvent::nearbyDoor);

  public final int minDread;
  private final Function<ServerPlayer, Optional<BlockPos>> place;

  HorrorEvent(int minDread, Function<ServerPlayer, Optional<BlockPos>> place) {
    this.minDread = minDread;
    this.place = place;
  }

  /** Only this player gets it. Returns false if it doesn't fit where they are. */
  public boolean run(ServerPlayer player) {
    Optional<BlockPos> pos = place.apply(player);
    pos.ifPresent(at ->
      PacketDistributor.sendToPlayer(player, new ScarePayload(this, at))
    );
    return pos.isPresent();
  }

  /** Only counts while the player is under a roof. */
  private static Optional<BlockPos> nearbyDoor(ServerPlayer player) {
    BlockPos pos = player.blockPosition();
    if (player.level().canSeeSky(pos)) return Optional.empty();
    return BlockPos.findClosestMatch(pos, 8, 3, near ->
      player.level().getBlockState(near).is(BlockTags.WOODEN_DOORS)
    );
  }
}
