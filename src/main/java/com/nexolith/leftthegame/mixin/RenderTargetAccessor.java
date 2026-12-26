package com.nexolith.leftthegame.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets us swap what the game paints on */
@Mixin(RenderTarget.class)
public interface RenderTargetAccessor {
  @Accessor
  void setColorTextureId(int id);
}
