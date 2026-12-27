package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.client.look.Land;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells us when the land changes, so its shadow can too */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {

  @Inject(method = "setBlocksDirty", at = @At("HEAD"))
  private void block(
    BlockPos pos,
    BlockState before,
    BlockState after,
    CallbackInfo info
  ) {
    Land.changed(pos);
  }

  /** New chunks get their light a bit later than their blocks, and that ends up here */
  @Inject(method = "setSectionDirtyWithNeighbors", at = @At("HEAD"))
  private void chunk(int x, int y, int z, CallbackInfo info) {
    Land.changed(x, y, z);
  }
}
