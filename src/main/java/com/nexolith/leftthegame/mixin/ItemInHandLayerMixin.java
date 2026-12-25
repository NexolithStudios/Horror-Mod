package com.nexolith.leftthegame.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.nexolith.leftthegame.client.held.Held;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws our light in the hand instead of the flat item */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerMixin {

  @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
  private void held(
    LivingEntity holder,
    ItemStack stack,
    ItemDisplayContext context,
    HumanoidArm arm,
    PoseStack pose,
    MultiBufferSource buffers,
    int light,
    CallbackInfo info
  ) {
    var model = ((RenderLayer<?, ?>) (Object) this).getParentModel();
    boolean done = Held.inHand(holder, stack, arm, model, pose, buffers, light);
    if (done) info.cancel();
  }
}
