package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.nexolith.leftthegame.fake.FakePlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The night never waits for a fake who's still up */
@Mixin(SleepStatus.class)
abstract class SleepStatusMixin {

  @ModifyExpressionValue(
    method = "update",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"
    )
  )
  private boolean ignoreFakes(boolean spectator, @Local ServerPlayer player) {
    return spectator || (player instanceof FakePlayer && !player.isSleeping());
  }
}
