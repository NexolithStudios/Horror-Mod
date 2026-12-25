package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.nexolith.leftthegame.Config;
import com.nexolith.leftthegame.Look;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/** Fog, light and lamp glow over the world, then a film look under the HUD */
public final class Mist {

  // At night, at sunset and by day
  private static final int[] NEAR = { 0x131B26, 0x2B180B, 0x292D2D };
  private static final int[] FAR = { 0x6182A3, 0xA86E36, 0x949C99 };
  private static final int[] LIGHT = { 0x99B5D6, 0xFF9E4D, 0xFAF0D6 };

  private static final Minecraft MC = Minecraft.getInstance();
  private static RenderTarget full, small, soft;
  private static float strength, fog;
  /** 1 under open sky, 0 deep in a cave */
  private static float open = 1;

  public static void onTick(ClientTickEvent.Post event) {
    if (MC.level == null || MC.player == null) return;
    // Slow enough that nobody sees it change, unless they just got here
    float speed = MC.player.tickCount < 40 ? 1 : 0.01F;
    BlockPos eye = BlockPos.containing(MC.player.getEyePosition());
    float sky = MC.level.getBrightness(LightLayer.SKY, eye) / 5F;
    open += (Math.min(sky, 1) - open) * Math.min(speed * 5, 1);
    fog += (Look.current.fog() - fog) * Math.min(speed * 3, 1);
    strength += (Look.current.strength() - strength) * speed;
    if (!allowed()) strength = 0;
    if (strength > 0) Lamps.tick(MC.player);
  }

  /** The Nether and the End keep their own look, and so do shader packs */
  private static boolean allowed() {
    return (
      Config.SHADERS.get() &&
      Shaders.ready() &&
      MC.level.dimensionType().hasSkyLight() &&
      !packInUse()
    );
  }

  private static boolean packInUse() {
    if (!ModList.get().isLoaded("iris")) return false;
    try {
      Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
      Object iris = api.getMethod("getInstance").invoke(null);
      return (boolean) api.getMethod("isShaderPackInUse").invoke(iris);
    } catch (ReflectiveOperationException e) {
      return false;
    }
  }

  public static void onWorld(RenderLevelStageEvent event) {
    if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
    if (strength < 0.004F) return;
    RenderTarget main = MC.getMainRenderTarget();
    full = fit(full, main.width, main.height);
    small = fit(small, main.width / 4, main.height / 4);
    soft = fit(soft, main.width / 4, main.height / 4);

    float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
    float angle = MC.level.getSunAngle(partial);
    float height = Mth.cos(angle);
    float day = Mth.clamp((height - 0.18F) / 0.25F, 0, 1);
    float night = Mth.clamp((-height - 0.02F) / 0.16F, 0, 1);
    float dark = 1 - day * open;
    float moon = Mth.lerp(night, 1, 0.3F + 0.7F * MC.level.getMoonBrightness());
    // The light dims in the rain, and while the sun and moon trade places
    float shine = moon * (1 - 0.8F * MC.level.getRainLevel(partial));
    shine *= Mth.clamp(Math.abs(height + 0.04F) * 10, 0, 1);
    Vector3f light = new Vector3f(-Mth.sin(angle), height, 0);
    if (height < -0.04F) light.negate();
    float thin = 0.005F + 0.009F * dark * open;
    float density = (Mth.lerp(fog, thin, 0.056F) * Config.FOG.get()) / 100;

    Vec3 camera = event.getCamera().getPosition();
    Matrix4f[] lamps = Lamps.pack(camera, partial);
    Matrix4f view = new Matrix4f(event.getProjectionMatrix());
    view.mul(event.getModelViewMatrix());
    // Fabulous graphics wipes the depth, but its water layer keeps a copy
    RenderTarget water = MC.levelRenderer.getTranslucentTarget();
    RenderTarget depth = water == null ? main : water;

    ShaderInstance mist = Shaders.mist;
    mist.setSampler("SceneSampler", main);
    mist.setSampler("DepthSampler", depth.getDepthTextureId());
    mist.safeGetUniform("View").set(view);
    mist.safeGetUniform("InvView").set(view.invert(new Matrix4f()));
    mist.safeGetUniform("LampsA").set(lamps[0]);
    mist.safeGetUniform("LampsB").set(lamps[1]);
    mist.safeGetUniform("LightDir").set(light);
    mist.safeGetUniform("LightColor").set(color(LIGHT, day, night).mul(shine));
    mist.safeGetUniform("NearColor").set(color(NEAR, day, night));
    mist.safeGetUniform("FarColor").set(color(FAR, day, night).mul(moon));
    mist.safeGetUniform("Cam").set(camera.toVector3f());
    mist.safeGetUniform("Open").set(open);
    mist.safeGetUniform("Dark").set(dark);
    mist.safeGetUniform("Density").set(density);
    mist
      .safeGetUniform("Strength")
      .set(blind(event.getCamera()) ? 0 : strength);
    Shaders.draw(mist, full);
    blur(full, small, 6F / main.width, 0);
    blur(small, soft, 0, 6F / main.height);
    main.bindWrite(true);
    full.blitToScreen(main.width, main.height);
  }

  public static void onHud(RenderGuiEvent.Pre event) {
    if (MC.level == null || full == null || strength < 0.004F) return;
    RenderTarget main = MC.getMainRenderTarget();
    ShaderInstance film = Shaders.film;
    film.setSampler("SceneSampler", main);
    film.setSampler("GlowSampler", soft);
    film.safeGetUniform("Grain").set(Config.GRAIN.get() / 100F);
    film.safeGetUniform("Strength").set(strength);
    Shaders.draw(film, full);
    main.bindWrite(true);
    full.blitToScreen(main.width, main.height);
  }

  /** Water, lava, powder snow and blindness already hide everything */
  private static boolean blind(Camera camera) {
    return (
      camera.getFluidInCamera() != FogType.NONE ||
      MC.player.hasEffect(MobEffects.BLINDNESS) ||
      MC.player.hasEffect(MobEffects.DARKNESS)
    );
  }

  private static Vector3f color(int[] colors, float day, float night) {
    return Vec3.fromRGB24(colors[1])
      .lerp(Vec3.fromRGB24(colors[2]), day)
      .lerp(Vec3.fromRGB24(colors[0]), night)
      .toVector3f();
  }

  private static void blur(
    RenderTarget from,
    RenderTarget to,
    float x,
    float y
  ) {
    Shaders.glow.setSampler("SceneSampler", from);
    Shaders.glow.safeGetUniform("Step").set(x, y);
    Shaders.draw(Shaders.glow, to);
  }

  private static RenderTarget fit(RenderTarget target, int width, int height) {
    if (target == null) target = new TextureTarget(1, 1, false, false);
    if (target.width != width || target.height != height) {
      target.resize(width, height, false);
      target.setFilterMode(GL11.GL_LINEAR);
    }
    return target;
  }
}
