package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nexolith.leftthegame.fake.FakePeople;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {

  /** "1/2 players sleeping", which the game hides while you're alone */
  @WrapOperation(
    method = "announceSleepStatus",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/server/MinecraftServer;isSingleplayer()Z"
    )
  )
  private boolean alone(MinecraftServer server, Operation<Boolean> original) {
    return original.call(server) && FakePeople.online(server).isEmpty();
  }
}
