package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.nexolith.leftthegame.Config;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/** Sunlight, moonlight and torches that throw real shadows, and the air in between */
public final class Light {

  private static final Minecraft MC = Minecraft.getInstance();
  /** How solid the game's own picture of water is, up to 255 */
  private static int opaque = 180;
  /** 1 while the sun or the moon shines on your hand */
  private static float sunlit;
  /** 1 while there's only water between you and the sky */
  private static float sea;
  /** Whether any flames that move got drawn since the last time */
  private static boolean flames;
  /** Whether the last number still says who's there */
  private static boolean marking;
  /** How everything gets drawn on whoever burns, and on whoever shines without burning */
  private static final Map<RenderType, RenderType> BURNING = new HashMap<>();
  private static final Map<RenderType, RenderType> SHINING = new HashMap<>();
  /** Everything about this frame that the mist still has to know after the rain */
  private static Consumer<ShaderInstance> known;

  public static void onTick(ClientTickEvent.Post event) {
    if (!Mood.on()) {
      Film.giveBack();
      Land.clear();
      Lamps.clear();
      Shadows.free();
      Canvas.free();
      Sky.forget();
      return;
    }
    Vec3 eye = MC.player.getEyePosition();
    Lamps.tick(eye);
    float[] light = Mood.get("Light");
    Vec3 far = eye.add(light[0] * 80, light[1] * 80, light[2] * 80);
    var look = new ClipContext(
      eye,
      far,
      ClipContext.Block.VISUAL,
      ClipContext.Fluid.NONE,
      MC.player
    );
    boolean free = MC.level.clip(look).getType() == HitResult.Type.MISS;
    sunlit = Mth.lerp(0.25F, sunlit, free ? 1 : 0);
    sea = Mth.lerp(0.08F, sea, openSea(eye) ? 1 : 0);
  }

  /** Goes straight up from your eyes until the water ends */
  private static boolean openSea(Vec3 eye) {
    var pos = BlockPos.containing(eye).mutable();
    while (MC.level.getFluidState(pos).is(FluidTags.WATER)) {
      pos.move(Direction.UP);
    }
    return MC.level.getBrightness(LightLayer.SKY, pos) > 11;
  }

  /** Puts everything back the way we need it after another mod drew the world */
  static void goOn() {
    MC.getEntityRenderDispatcher().setRenderShadow(!Sky.ours());
    float partial = MC.getTimer().getGameTimeDeltaPartialTick(true);
    MC.gameRenderer.lightTexture().updateLightTexture(partial);
  }

  public static void onStage(RenderLevelStageEvent event) {
    Stage stage = event.getStage();
    boolean ours = Sky.ours();
    // The round spots under everyone would only get in the way of the real ones
    if (stage == Stage.AFTER_SKY) {
      MC.getEntityRenderDispatcher().setRenderShadow(!ours);
    }
    if (!ours) return;
    RenderTarget main = MC.getMainRenderTarget();
    if (stage == Stage.AFTER_TRANSLUCENT_BLOCKS) keep(main);
    if (stage == Stage.AFTER_TRIPWIRE_BLOCKS) putBack(main);
    if (stage == Stage.AFTER_PARTICLES) shine(main);
    if (stage == Stage.AFTER_LEVEL) mist(main);
  }

  /** Distant Horizons writes over the last number everywhere, right before strings get drawn */
  private static void keep(RenderTarget main) {
    if (Others.land() == 0) return;
    Canvas.copy(main, kept(main), false);
    main.bindWrite(false);
  }

  private static void putBack(RenderTarget main) {
    if (Others.land() == 0) return;
    RenderSystem.colorMask(false, false, false, true);
    Shaders.draw("keep", main, shader -> {
      shader.setSampler("KeptSampler", kept(main));
    });
    RenderSystem.colorMask(true, true, true, true);
  }

  private static RenderTarget kept(RenderTarget main) {
    return Canvas.get("kept", main.width, main.height);
  }

  /** Resource packs can make water clearer */
  public static void onTextures(TextureAtlasStitchedEvent event) {
    TextureAtlas all = event.getAtlas();
    if (!all.location().equals(InventoryMenu.BLOCK_ATLAS)) return;
    var still = ResourceLocation.withDefaultNamespace("block/water_still");
    opaque = all.getSprite(still).getPixelRGBA(0, 0, 0) >>> 24;
  }

  /** How much of the ground water hides. Some magic makes it clearer too */
  private static float hides() {
    int color = IClientFluidTypeExtensions.of(Fluids.WATER).getTintColor();
    return (opaque * (color >>> 24)) / (255F * 255F);
  }

  /** The blocks are done. Everything that moves leaves a 1 in the last number from here on */
  public static void beforeCreatures() {
    if (!Sky.ours()) return;
    marking = true;
    forget(MC.getMainRenderTarget());
  }

  /**
   * Right before something gets drawn. Cracks belong to their block, so they leave that number
   * alone. Parts that shine in the dark get added on top of it, the same way as eyes
   */
  public static void before(RenderType type) {
    if (!marking || !Film.drawing()) return;
    var glows = GameRenderer.getRendertypeEntityTranslucentEmissiveShader();
    if (ModelBakery.DESTROY_TYPES.contains(type)) {
      RenderSystem.blendFuncSeparate(
        SourceFactor.DST_COLOR,
        DestFactor.SRC_COLOR,
        SourceFactor.ZERO,
        DestFactor.ONE
      );
    } else if (
      RenderSystem.getShader() == glows &&
      type.toString().contains("translucent_transparency")
    ) {
      RenderSystem.blendFuncSeparate(
        SourceFactor.SRC_ALPHA,
        DestFactor.ONE_MINUS_SRC_ALPHA,
        SourceFactor.ONE,
        DestFactor.ONE
      );
    }
  }

  /** Sparks belong to their torch, so they leave it alone as well */
  public static void beforeSparks() {
    if (Sky.ours()) RenderSystem.colorMask(true, true, true, false);
  }

  public static void afterSparks() {
    if (Sky.ours()) RenderSystem.colorMask(true, true, true, true);
  }

  /** Water is about to cover some of the ground, and we still want to see what's below */
  public static void beforeWater() {
    if (!Sky.ours()) return;
    marking = false;
    RenderSystem.colorMask(true, true, true, true);
    RenderTarget main = MC.getMainRenderTarget();
    Canvas.copy(main, solid(main), true);
    // From here on the last number counts how much gets covered. Water always covers the same,
    // so we can tell where it is no matter how far away
    forget(main);
  }

  /** Flames that move get this color, so the light finds them again. It looks white all the same */
  public static int flame() {
    if (!Film.drawing()) return -1;
    flames = true;
    return 0xCCFFFFFF;
  }

  /** Whoever burns is drawn as bright as a torch even in the dark, so they leave a 0.95 instead of a 1 */
  public static void burning(
    MultiBufferSource all,
    Consumer<MultiBufferSource> draw
  ) {
    marked(all, draw, BURNING, 0.95F);
  }

  /** Blazes, allays and others shine on their own. They leave a 0.97 */
  public static void shining(
    MultiBufferSource all,
    Consumer<MultiBufferSource> draw
  ) {
    marked(all, draw, SHINING, 0.97F);
  }

  private static void marked(
    MultiBufferSource all,
    Consumer<MultiBufferSource> draw,
    Map<RenderType, RenderType> known,
    float mark
  ) {
    if (!Film.drawing()) {
      draw.accept(all);
      return;
    }
    // Some get made new every frame, like the glow around a charged creeper
    if (known.size() > 500) known.clear();
    Buffers.during(
      all,
      type -> known.computeIfAbsent(type, plain -> marked(plain, mark)),
      draw
    );
  }

  /**
   * The mixing writes that number, because see-through things would let a bit of the sky shine
   * through with a color like that. Glints and eyes only add something on top, so they stay, and
   * names and outlines are no part of anybody
   */
  private static RenderType marked(RenderType type, float mark) {
    String state = type.toString();
    boolean clear = state.contains("translucent_transparency");
    boolean full = state.contains("no_transparency");
    boolean colored = type.format().contains(VertexFormatElement.COLOR);
    boolean name =
      type.format() == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP;
    if (!colored || name || type.isOutline() || (!clear && !full)) return type;
    SourceFactor much = clear ? SourceFactor.SRC_ALPHA : SourceFactor.ONE;
    DestFactor rest = clear ? DestFactor.ONE_MINUS_SRC_ALPHA : DestFactor.ZERO;
    return new RenderType(
      "marked",
      type.format(),
      type.mode(),
      type.bufferSize(),
      type.affectsCrumbling(),
      type.sortOnUpload(),
      () -> {
        type.setupRenderState();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
          much,
          rest,
          SourceFactor.CONSTANT_ALPHA,
          rest
        );
        GL14.glBlendColor(0, 0, 0, mark);
        // Parts that shine still count as eyes
        before(type);
      },
      () -> {
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        type.clearRenderState();
      }
    ) {
      @Override
      public Optional<RenderType> outline() {
        return type.outline();
      }
    };
  }

  /** Blocks that fall or get pushed look like all others, so they leave a 0.9 */
  public static MultiBufferSource blocks(MultiBufferSource all) {
    if (!Film.drawing()) return all;
    return type -> {
      VertexConsumer faces = all.getBuffer(type);
      boolean block = type.format() == DefaultVertexFormat.BLOCK;
      // Ice and colored glass need that number to be see-through
      if (!block || type == RenderType.translucentMovingBlock()) return faces;
      return tint(faces, 255, 230);
    };
  }

  /**
   * Maps are the only pictures on a wall that the game doesn't shade. Our light counts on it, so
   * this does the same as for everything else that isn't a block
   */
  public static MultiBufferSource map(MultiBufferSource all, PoseStack pose) {
    if (!Film.drawing()) return all;
    Vector3f n = pose.last().transformNormal(0, 0, -1, new Vector3f());
    float one = Math.max(n.dot(0.1617F, 0.8085F, -0.5659F), 0);
    float two = Math.max(n.dot(-0.1617F, 0.8085F, 0.5659F), 0);
    int shade = Math.round(Math.min(0.4F + 0.6F * (one + two), 1) * 255);
    return type -> tint(all.getBuffer(type), shade, 255);
  }

  /** Makes every color darker, and the last number too. 255 leaves it as it is */
  private static VertexConsumer tint(VertexConsumer faces, int rgb, int last) {
    return new VertexConsumerWrapper(faces) {
      @Override
      public VertexConsumer setColor(int r, int g, int b, int a) {
        return super.setColor(
          (r * rgb) / 255,
          (g * rgb) / 255,
          (b * rgb) / 255,
          (a * last) / 255
        );
      }
    };
  }

  /** Sets the last number to 0 everywhere */
  private static void forget(RenderTarget main) {
    main.bindWrite(false);
    RenderSystem.colorMask(false, false, false, true);
    RenderSystem.clearColor(0, 0, 0, 0);
    RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
    RenderSystem.colorMask(true, true, true, true);
  }

  private static RenderTarget solid(RenderTarget main) {
    RenderTarget solid = Canvas.get("solid", main.width, main.height, true);
    // Some mods change how the game stores depth, and copying only works if both are the same
    if (main.isStencilEnabled()) solid.enableStencil();
    return solid;
  }

  /** Comes last, because fog also hides the rain */
  private static void mist(RenderTarget main) {
    if (known == null) return;
    Levels.show();
    RenderTarget small = part("small", main, 4);
    if (Mood.get("Fog")[0] > 0) glow(main, small, part("soft", main, 4));
    RenderTarget lit = misty(main);
    mist(lit, small, 0);
    known = null;
    Canvas.copy(lit, main, false);
    main.bindWrite(true);
  }

  /** Whatever glows in thick fog, small and blurred in one direction after the other */
  private static void glow(
    RenderTarget main,
    RenderTarget small,
    RenderTarget soft
  ) {
    mist(small, soft, 1);
    blur(small, soft, 6F / main.width, 0);
    blur(soft, small, 0, 6F / main.height);
  }

  private static void mist(RenderTarget to, RenderTarget glow, float glowing) {
    Shaders.draw(
      "mist",
      to,
      known.andThen(shader -> {
        shader.setSampler("GlowSampler", glow);
        shader.safeGetUniform("Glowing").set(glowing);
      })
    );
  }

  private static void blur(
    RenderTarget from,
    RenderTarget to,
    float x,
    float y
  ) {
    Shaders.draw("glow", to, shader -> {
      shader.setSampler("SceneSampler", from);
      shader.safeGetUniform("Step").set(x, y);
    });
  }

  /** Its last number says how much of the old fog is there */
  static RenderTarget misty(RenderTarget main) {
    return Canvas.get("lit", main.width, main.height);
  }

  private static void shine(RenderTarget main) {
    Land.update();
    Creatures.look();
    List<Lamps.Shining> lamps = Lamps.shining(Frame.camera);
    Shadows.draw(lamps);
    hand();
    MC.gameRenderer.lightTexture().turnOnLightLayer();
    int table = RenderSystem.getShaderTexture(2);
    int land = Others.land();
    float end = MC.gameRenderer.getRenderDistance();
    RenderTarget solid = solid(main);
    Consumer<ShaderInstance> all = shader -> {
      shader.setSampler("DepthSampler", main.getDepthTextureId());
      shader.setSampler("SolidSampler", solid);
      shader.setSampler("SolidDepthSampler", solid.getDepthTextureId());
      shader.setSampler("TableSampler", table);
      Shadows.fill(shader);
      shader.safeGetUniform("LampsA").set(Lamps.pack(lamps, 0));
      shader.safeGetUniform("LampsB").set(Lamps.pack(lamps, 4));
      // Where the world fades into the sky, or where the land of Distant Horizons begins
      shader.safeGetUniform("Edge").set(land > 0 ? 1e6F : end);
      shader.safeGetUniform("Beyond").set(land > 0 ? end : 0);
      shader.safeGetUniform("Under").set(under());
      shader.safeGetUniform("Hides").set(hides());
      shader.safeGetUniform("Sea").set(sea);
      shader.safeGetUniform("Flames").set(flames ? 1F : 0F);
    };

    Levels.show();
    RenderTarget corners = part("corners", main, 2);
    RenderTarget lit = Canvas.get("lit", main.width, main.height);
    RenderTarget haze = part("haze", main, Config.low() ? 4 : 2);
    RenderTarget sky = Canvas.get("sky", main.width, main.height);
    RenderTarget done = Canvas.get("done", main.width, main.height);
    Shaders.draw("occlusion", corners, all);
    Shaders.draw(
      "light",
      lit,
      all.andThen(shader -> {
        shader.setSampler("CornerSampler", corners);
        shader.setSampler("SkySampler", sky);
        shader.setSampler("BeyondSampler", land);
      })
    );
    flames = false;
    if (under() > 0) Shaders.draw("haze", haze, all);
    Shaders.draw(
      "merge",
      done,
      all.andThen(shader -> {
        shader.setSampler("LitSampler", lit);
        shader.setSampler("HazeSampler", haze);
        shader.setSampler("DyeSampler", Waters.map());
        shader.setSampler("SkySampler", sky);
        Sky.fill(shader);
      })
    );
    Matrix4f[] foggy = FogLamps.pack(Frame.camera);
    known = all.andThen(shader -> {
      shader.setSampler("SkySampler", sky);
      shader.setSampler("BeyondSampler", land);
      shader.safeGetUniform("FogLampsA").set(foggy[0]);
      shader.safeGetUniform("FogLampsB").set(foggy[1]);
    });
    Canvas.copy(done, main, false);
    main.bindWrite(true);
    // Rain comes after all this, and whoever is blind shouldn't see it either
    float[] shut = Mood.get("Shut");
    if (shut[2] == 0) return;
    RenderSystem.setShaderFogStart(shut[0]);
    RenderSystem.setShaderFogEnd(shut[1]);
    RenderSystem.setShaderFogColor(0, 0, 0, shut[2]);
  }

  private static RenderTarget part(String name, RenderTarget main, int part) {
    return Canvas.get(name, main.width / part, main.height / part);
  }

  private static float under() {
    var fluid = MC.gameRenderer.getMainCamera().getFluidInCamera();
    return fluid == FogType.WATER ? 1 : 0;
  }

  /** The game draws your hand after all this, so it only gets told how much brighter it should be */
  private static void hand() {
    BlockPos eye = BlockPos.containing(MC.player.getEyePosition());
    int torch = MC.level.getBrightness(LightLayer.BLOCK, eye);
    int sky = MC.level.getBrightness(LightLayer.SKY, eye);
    float[] light = Mood.get("LightColor");
    float[] more = { 1, 1, 1 };
    // Without a hand there can still be a picture of water in front of everything, and that one is fine
    boolean gone =
      MC.player.isInvisible() &&
      MC.player.getMainHandItem().isEmpty() &&
      MC.player.getOffhandItem().isEmpty();
    boolean seen =
      MC.options.getCameraType().isFirstPerson() &&
      !MC.options.hideGui &&
      !MC.player.isScoping() &&
      !gone;
    for (int i = 0; seen && i < 3; i++) {
      float now = Gloom.light(i, torch, sky);
      more[i] = 1 + Math.min((light[i] * sunlit * 0.45F) / (now + 0.01F), 6);
    }
    Mood.put("HandLight", more);
  }
}
