package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.client.look.Buffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hands out our buffers while we draw somebody. Iris has its own too, so this has to come first */
@Mixin(value = RenderBuffers.class, priority = 900)
abstract class RenderBuffersMixin {

  @Inject(method = "bufferSource", at = @At("HEAD"), cancellable = true)
  private void ours(
    CallbackInfoReturnable<MultiBufferSource.BufferSource> info
  ) {
    if (Buffers.now() != null) info.setReturnValue(Buffers.now());
  }
}
