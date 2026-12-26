package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nexolith.leftthegame.client.look.Film;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Right before the world gets drawn, and right before anything gets drawn on top of it */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {

  /** Goes all the way around, so nobody can stop halfway and leave us with the game's picture */
  @WrapOperation(
    method = "render",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"
    )
  )
  private void film(
    GameRenderer game,
    DeltaTracker time,
    Operation<Void> world
  ) {
    Film.expose();
    world.call(game, time);
    Film.develop();
  }

  /** Other mods draw the world once more for their cameras, mirrors and portals */
  @WrapMethod(method = "renderLevel")
  private void count(DeltaTracker time, Operation<Void> world) {
    Film.begin();
    world.call(time);
    Film.end();
  }
}
