package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.client.held.Held;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Raises arms that hold a light, just before a punch gets added on top */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {

  @Shadow
  @Final
  public ModelPart rightArm;

  @Shadow
  @Final
  public ModelPart leftArm;

  @Inject(method = "setupAttackAnimation", at = @At("HEAD"))
  private void raise(LivingEntity holder, float age, CallbackInfo info) {
    Held.raise(holder, rightArm, leftArm);
  }
}
