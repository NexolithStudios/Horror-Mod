package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.nexolith.leftthegame.Config;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/** Where you stand, where you look and what time it is, for the frame being drawn */
public final class Frame {

  /** Patterns repeat after this many blocks, because far out numbers get coarse */
  private static final int WRAP = 32768;

  private static final Minecraft MC = Minecraft.getInstance();
  static final Matrix4f VIEW = new Matrix4f();
  private static final Matrix4f INVERSE = new Matrix4f();
  private static DynamicTexture noise;

  static Vec3 camera = Vec3.ZERO;
  static float partial;
  /** In seconds, since this world began */
  static double age;
  /** The same, but it starts over every 7 hours, just when all the waves repeat */
  static float clock;
  /** In ticks, now and one tick ago */
  private static double time, before;

  /**
   * The server sets the game's clock right every second. If it can't keep up, everything that
   * flows would hop back each time, so ours only runs a bit slower until they agree again
   */
  static void tick(boolean arrived) {
    if (arrived) {
      time = before = MC.level.getGameTime();
      return;
    }
    if (MC.isPaused()) return;
    before = time;
    if (!MC.level.tickRateManager().runsNormally()) return;
    double off = MC.level.getGameTime() - time - 1;
    boolean lost = Math.abs(off) > 200;
    time += 1 + (lost ? off : Mth.clamp(off * 0.01, -0.9, 1));
    if (lost) before = time;
  }

  static void begin(RenderLevelStageEvent event) {
    partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
    age = Mth.lerp(partial, before, time) / 20;
    clock = (float) (age % 25600);
    camera = event.getCamera().getPosition();
    VIEW.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
    VIEW.invert(INVERSE);
  }

  /** How far an entity is between two ticks. After /tick freeze only players still move */
  public static float partial(Entity entity) {
    boolean frozen = entity.level().tickRateManager().isEntityFrozen(entity);
    return MC.getTimer().getGameTimeDeltaPartialTick(!frozen);
  }

  static void fill(ShaderInstance shader) {
    RenderTarget main = MC.getMainRenderTarget();
    shader.setSampler("SceneSampler", main);
    shader.setSampler("DepthSampler", main.getDepthTextureId());
    shader.setSampler("NoiseSampler", noise());
    shader.safeGetUniform("View").set(VIEW);
    shader.safeGetUniform("InvView").set(INVERSE);
    shader.safeGetUniform("Cam").set(place(camera));
    // How far into its block the camera is, so shadows can line up with the pixels on blocks
    shader
      .safeGetUniform("Part")
      .set(
        (float) Mth.frac(camera.x),
        (float) Mth.frac(camera.y),
        (float) Mth.frac(camera.z)
      );
    shader.safeGetUniform("Clock").set(clock);
    shader.safeGetUniform("Low").set(Config.low() ? 1F : 0F);
  }

  static Vector3f place(Vec3 at) {
    return new Vector3f(
      (float) (at.x % WRAP),
      (float) at.y,
      (float) (at.z % WRAP)
    );
  }

  /** Lava, powder snow and honey from other mods hide everything, so then the game's own fog stays */
  static boolean blind(Camera camera) {
    FogType inside = camera.getFluidInCamera();
    if (inside != FogType.NONE) return inside != FogType.WATER;
    BlockPos at = camera.getBlockPosition();
    FluidState fluid = MC.level.getFluidState(at);
    double top = at.getY() + fluid.getHeight(MC.level, at);
    return camera.getPosition().y < top;
  }

  /** Random dots. Red is the same as green, just moved, which saves the shaders half their work */
  private static DynamicTexture noise() {
    if (noise != null) return noise;
    int[] dots = new Random(4321).ints(65536, 0, 256).toArray();
    NativeImage image = new NativeImage(256, 256, false);
    for (int i = 0; i < 65536; i++) {
      int x = i & 255;
      int y = i >> 8;
      int red = dots[(((y + 239) & 255) << 8) | ((x + 37) & 255)];
      image.setPixelRGBA(x, y, 0xFF000000 | (dots[i] << 8) | red);
    }
    noise = new DynamicTexture(image);
    noise.bind();
    set(GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
    set(GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    set(GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
    set(GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
    return noise;
  }

  private static void set(int what, int to) {
    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, what, to);
  }
}
