package com.nexolith.leftthegame.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.nexolith.leftthegame.client.look.Film;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Some mods make the game throw its picture away while we borrow it. It should only get its own */
@Mixin(RenderTarget.class)
abstract class RenderTargetMixin {

  @Inject(method = "destroyBuffers", at = @At("HEAD"))
  private void giveBack(CallbackInfo info) {
    Film.giveBack((RenderTarget) (Object) this);
  }
}
