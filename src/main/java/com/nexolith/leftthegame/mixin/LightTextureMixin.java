package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.client.look.Gloom;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps the game's light table for our own */
@Mixin(LightTexture.class)
abstract class LightTextureMixin {

  @Shadow
  private float blockLightRedFlicker;

  @Shadow
  private boolean updateLightTexture;

  /** Once per tick is enough, unless it's another mod's turn */
  @Inject(method = "updateLightTexture", at = @At("HEAD"))
  private void again(CallbackInfo info) {
    if (Gloom.turns()) updateLightTexture = true;
  }

  @ModifyArg(
    method = "updateLightTexture",
    at = @At(
      value = "INVOKE",
      target = "Lcom/mojang/blaze3d/platform/NativeImage;setPixelRGBA(III)V"
    ),
    index = 2
  )
  private int ours(int torch, int sky, int game) {
    return Gloom.at(torch, sky, game, blockLightRedFlicker);
  }
}
