package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nexolith.leftthegame.fake.body.Body;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SleepStatus.class)
abstract class SleepStatusMixin {

  /** Friends without a bed don't keep everyone else awake */
  @WrapOperation(
    method = "update",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"
    )
  )
  private boolean skip(ServerPlayer player, Operation<Boolean> original) {
    if (player instanceof Body body && !body.mind.sleepsToo()) return true;
    return original.call(player);
  }
}
