package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.client.look.Land;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same for light */
@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {

  @Inject(method = "onLightUpdate", at = @At("HEAD"))
  private void light(LightLayer layer, SectionPos at, CallbackInfo info) {
    if (layer == LightLayer.SKY) Land.changed(at.x(), at.y(), at.z());
    Land.dimmed(at);
  }
}
