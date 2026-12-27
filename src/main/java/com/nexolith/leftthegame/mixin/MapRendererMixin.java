package com.nexolith.leftthegame.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.nexolith.leftthegame.client.look.Light;
import net.minecraft.client.gui.MapRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Maps in item frames get the same light as the wall around them. The one in your hand stays as it is */
@Mixin(MapRenderer.class)
abstract class MapRendererMixin {

  @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true)
  private MultiBufferSource shade(
    MultiBufferSource buffers,
    PoseStack pose,
    MultiBufferSource same,
    MapId id,
    MapItemSavedData map,
    boolean framed,
    int light
  ) {
    // In a glowing frame it always gets this one, no matter how dark it is
    boolean glows = light == 15728850;
    return framed && !glows ? Light.map(buffers, pose) : buffers;
  }
}
