package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.nexolith.leftthegame.client.look.Film;
import net.minecraft.client.renderer.entity.ExperienceOrbRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Experience shines at night. Our nights are darker, so it needs more light for that */
@Mixin(ExperienceOrbRenderer.class)
abstract class ExperienceOrbRendererMixin {

  @ModifyReturnValue(
    method = "getBlockLightLevel(Lnet/minecraft/world/entity/ExperienceOrb;Lnet/minecraft/core/BlockPos;)I",
    at = @At("RETURN")
  )
  private int shine(int light) {
    return Film.drawing() ? 15 : light;
  }
}
