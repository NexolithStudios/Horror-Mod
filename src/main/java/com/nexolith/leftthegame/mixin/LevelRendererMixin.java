package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.client.look.Buffers;
import com.nexolith.leftthegame.client.look.Film;
import com.nexolith.leftthegame.client.look.Land;
import com.nexolith.leftthegame.client.look.Light;
import com.nexolith.leftthegame.client.look.Sky;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps the game's sky and its bright blue rain for ours, and tells us when to look at the land */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {

  @Unique
  private static final ResourceLocation RAIN = LeftTheGame.id(
    "textures/environment/rain.png"
  );

  @Inject(
    method = { "renderSky", "renderClouds" },
    at = @At("HEAD"),
    cancellable = true
  )
  private void ours(CallbackInfo info) {
    if (Sky.ours()) info.cancel();
  }

  /** The game tells its profiler what comes next, and so we know it too */
  @Inject(
    method = "renderLevel",
    at = @At(
      value = "INVOKE_STRING",
      target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
      args = "ldc=entities"
    )
  )
  private void creatures(CallbackInfo info) {
    Light.beforeCreatures();
  }

  @Inject(
    method = "renderLevel",
    at = @At(
      value = "INVOKE_STRING",
      target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
      args = "ldc=solid_particles"
    )
  )
  private void sparks(CallbackInfo info) {
    Light.beforeSparks();
  }

  /** Iris only draws everyone who moves right after this. Without it they are long done */
  @Inject(
    method = "renderLevel",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/client/particle/ParticleEngine;render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
      ordinal = 1,
      shift = At.Shift.AFTER
    ),
    require = 0
  )
  private void afterSparks(CallbackInfo info) {
    Light.afterSparks();
  }

  @Inject(
    method = "renderLevel",
    at = @At(
      value = "INVOKE_STRING",
      target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
      args = "ldc=translucent"
    )
  )
  private void water(CallbackInfo info) {
    Light.beforeWater();
  }

  /** Armor made with GeckoLib asks for yet other buffers when it glows. Ours do the glow on their own */
  @ModifyReturnValue(method = "shouldShowEntityOutlines", at = @At("RETURN"))
  private boolean glow(boolean shown) {
    return shown && Buffers.now() == null;
  }

  @ModifyExpressionValue(
    method = "renderLevel",
    at = @At(
      value = "FIELD",
      target = "Lnet/minecraft/client/renderer/LevelRenderer;transparencyChain:Lnet/minecraft/client/renderer/PostChain;"
    )
  )
  private PostChain rest(PostChain fabulous) {
    return Film.drawing() ? null : fabulous;
  }

  @ModifyExpressionValue(
    method = "renderLevel",
    at = @At(
      value = "FIELD",
      target = "Lnet/minecraft/client/renderer/LevelRenderer;translucentTarget:Lcom/mojang/blaze3d/pipeline/RenderTarget;"
    )
  )
  private RenderTarget rest(RenderTarget fabulous) {
    return Film.drawing() ? null : fabulous;
  }

  /** But everything it needs has to stay, for when our look is off again */
  @ModifyExpressionValue(
    method = "graphicsChanged",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/client/Minecraft;useShaderTransparency()Z"
    )
  )
  private boolean stay(boolean fabulous) {
    if (!Film.drawing()) return fabulous;
    var graphics = Minecraft.getInstance().options.graphicsMode().get();
    return graphics == GraphicsStatus.FABULOUS;
  }

  @Inject(method = "allChanged", at = @At("TAIL"))
  private void redo(CallbackInfo info) {
    Land.redo();
  }

  @ModifyArg(
    method = "renderSnowAndRain",
    at = @At(
      value = "INVOKE",
      target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderTexture(ILnet/minecraft/resources/ResourceLocation;)V",
      ordinal = 0
    ),
    index = 1,
    require = 0
  )
  private ResourceLocation rain(ResourceLocation blue) {
    return Sky.ours() ? RAIN : blue;
  }
}
