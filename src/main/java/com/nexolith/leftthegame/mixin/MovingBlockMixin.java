package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.client.look.Light;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.PistonHeadRenderer;
import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The game lights blocks and creatures differently, and blocks that move are still blocks */
@Mixin({ FallingBlockRenderer.class, PistonHeadRenderer.class })
abstract class MovingBlockMixin {

  @ModifyVariable(
    method = {
      "render(Lnet/minecraft/world/entity/item/FallingBlockEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
      "renderBlock",
    },
    at = @At("HEAD"),
    argsOnly = true,
    require = 0
  )
  private MultiBufferSource mark(MultiBufferSource buffers) {
    return Light.blocks(buffers);
  }
}
