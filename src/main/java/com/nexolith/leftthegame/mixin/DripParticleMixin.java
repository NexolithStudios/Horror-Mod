package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.client.look.Sky;
import net.minecraft.client.particle.DripParticle;
import net.minecraft.client.particle.TextureSheetParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Water that drips from leaves and stones, just as pale as the rain */
@Mixin(DripParticle.class)
abstract class DripParticleMixin {

  @Inject(
    method = {
      "createWaterHangParticle",
      "createWaterFallParticle",
      "createDripstoneWaterHangParticle",
      "createDripstoneWaterFallParticle",
    },
    at = @At("RETURN")
  )
  private static void grey(CallbackInfoReturnable<TextureSheetParticle> info) {
    if (Sky.ours()) info.getReturnValue().setColor(0.65F, 0.72F, 0.75F);
  }
}
