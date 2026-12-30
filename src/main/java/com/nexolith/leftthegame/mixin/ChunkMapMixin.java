package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.fake.FakePlayer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fakes don't load the world around them, or five of them would be as heavy as five players */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {

  @Inject(method = "skipPlayer", at = @At("HEAD"), cancellable = true)
  private void skipFakes(
    ServerPlayer player,
    CallbackInfoReturnable<Boolean> skip
  ) {
    if (player instanceof FakePlayer) skip.setReturnValue(true);
  }
}
