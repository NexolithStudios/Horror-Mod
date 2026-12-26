package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.nexolith.leftthegame.client.look.Film;
import com.nexolith.leftthegame.client.look.Light;
import java.util.function.Consumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Tells our light who burns, where their flames are, and who shines without any */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {

  @WrapOperation(
    method = "render",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
    )
  )
  private void marked(
    EntityRenderer<Entity> renderer,
    Entity entity,
    float yaw,
    float partial,
    PoseStack pose,
    MultiBufferSource all,
    int light,
    Operation<Void> draw
  ) {
    // Only blazes and others that shine on their own get here with a 15. Their colors would look
    // like in front of a torch, so they need the one light that's always white
    boolean shines = Film.drawing() && LightTexture.block(light) == 15;
    int own = shines ? LightTexture.FULL_BRIGHT : light;
    Consumer<MultiBufferSource> into = buffers ->
      draw.call(renderer, entity, yaw, partial, pose, buffers, own);
    if (shines) Light.shining(all, into);
    else if (entity.isOnFire()) Light.burning(all, into);
    else into.accept(all);
  }

  @ModifyArg(
    method = "fireVertex",
    at = @At(
      value = "INVOKE",
      target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setColor(I)Lcom/mojang/blaze3d/vertex/VertexConsumer;"
    ),
    require = 0
  )
  private static int glow(int color) {
    return Light.flame();
  }
}
