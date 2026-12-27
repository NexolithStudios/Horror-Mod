package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.nexolith.leftthegame.client.look.Sky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SuspendedParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The violet dots under water become pale dust that floats around */
@Mixin(SuspendedParticle.UnderwaterProvider.class)
abstract class UnderwaterProviderMixin {

  @ModifyReturnValue(
    method = "createParticle(Lnet/minecraft/core/particles/SimpleParticleType;Lnet/minecraft/client/multiplayer/ClientLevel;DDDDDD)Lnet/minecraft/client/particle/Particle;",
    at = @At("RETURN")
  )
  private Particle pale(
    Particle dust,
    SimpleParticleType type,
    ClientLevel level,
    double x,
    double y,
    double z
  ) {
    if (!Sky.ours()) return dust;
    // Where it's dark you'd only see black dots in front of the blue
    BlockPos at = BlockPos.containing(x, y, z);
    if (level.getRawBrightness(at, 0) < 7) return null;
    dust.setColor(0.55F, 0.6F, 0.55F);
    return dust;
  }
}
