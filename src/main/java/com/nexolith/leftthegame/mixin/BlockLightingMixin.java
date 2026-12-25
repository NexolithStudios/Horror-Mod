package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.nexolith.leftthegame.client.held.Glow;
import net.minecraft.world.level.lighting.BlockLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets held lights shine as if they were blocks */
@Mixin(BlockLightEngine.class)
abstract class BlockLightEngineMixin {

  @ModifyReturnValue(method = "getEmission", at = @At("RETURN"))
  private int held(int light, long pos) {
    return Math.max(light, Glow.at(pos));
  }
}
