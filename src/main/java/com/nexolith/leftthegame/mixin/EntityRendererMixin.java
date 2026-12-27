package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.nexolith.leftthegame.client.look.Film;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Whoever burns gets the very brightest light, but that one is for those who shine on their own */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {

  @ModifyReturnValue(method = "getBlockLightLevel", at = @At("RETURN"))
  private int warm(int light) {
    return Film.drawing() ? Math.min(light, 14) : light;
  }
}
