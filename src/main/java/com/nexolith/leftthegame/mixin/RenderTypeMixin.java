package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.client.look.Light;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cracks and glowing eyes get recognized by how they're drawn, because other mods change when. If
 * one of them needs this spot for itself, the game still has to start
 */
@Mixin(RenderType.class)
abstract class RenderTypeMixin {

  @Inject(
    method = "draw",
    at = @At(
      value = "INVOKE",
      target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"
    ),
    require = 0
  )
  private void before(CallbackInfo info) {
    Light.before((RenderType) (Object) this);
  }
}
