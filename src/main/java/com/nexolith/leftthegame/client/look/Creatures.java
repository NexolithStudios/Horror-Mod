package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.nexolith.leftthegame.Config;
import com.nexolith.leftthegame.LeftTheGame;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.lwjgl.opengl.GL13;

/** What every creature near you looks like this frame, kept so all the lights can use it */
public final class Creatures implements MultiBufferSource {

  /** In blocks. Dropped items and other small things stop throwing shadows a lot earlier */
  private static final int REACH = 110,
    SMALL_REACH = 24;
  /** Closest first. Somebody might have a farm with hundreds of cows */
  private static final int MOST = 64,
    MOST_LOW = 20;

  private static final Minecraft MC = Minecraft.getInstance();
  /** You're separate, because the torch in your own hand shouldn't throw your shadow */
  private static final Creatures OTHERS = new Creatures();
  private static final Creatures ME = new Creatures();
  /** Some mods might not expect to be drawn like this, so those just get no shadow */
  private static final Set<EntityType<?>> BROKEN = new HashSet<>();
  /** Whose shadow it's about right now */
  private static Entity drawn;

  /** Roughly where each one is from the camera, and how big */
  static final List<Ball> BALLS = new ArrayList<>();

  record Ball(Vec3 at, float size, boolean me) {}

  /** All faces that share one texture */
  private static final class Skin {

    final ByteBufferBuilder memory = new ByteBufferBuilder(1 << 16);
    final VertexBuffer faces = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
    BufferBuilder building;
    int texture;
  }

  private final List<Skin> spare = new ArrayList<>();
  private final List<Skin> done = new ArrayList<>();
  private final Map<RenderType, Skin> parts = new LinkedHashMap<>();

  static void look() {
    BALLS.clear();
    OTHERS.start();
    ME.start();
    List<Entity> near = new ArrayList<>();
    MC.level.entitiesForRendering().forEach(entity -> {
      if (counts(entity)) near.add(entity);
    });
    near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(Frame.camera)));
    int most = Config.low() ? MOST_LOW : MOST;
    near.stream().limit(most).forEach(Creatures::add);
    MC.getMainRenderTarget().bindWrite(false);
    OTHERS.finish();
    ME.finish();
    VertexBuffer.unbind();
  }

  private static boolean counts(Entity entity) {
    if (entity.isSpectator() || entity.isInvisible()) return false;
    if (BROKEN.contains(entity.getType())) return false;
    int reach = size(entity) < 0.7F ? SMALL_REACH : REACH;
    return entity.distanceToSqr(Frame.camera) < reach * reach;
  }

  private static float size(Entity entity) {
    return Math.max(entity.getBbWidth(), entity.getBbHeight());
  }

  private static void add(Entity entity) {
    boolean me = entity == MC.player;
    float size = size(entity);
    Vec3 at = entity
      .getPosition(entity.tickCount == 0 ? 1 : Frame.partial(entity))
      .subtract(Frame.camera);
    BALLS.add(new Ball(at.add(0, size / 2, 0), size * 0.8F + 0.5F, me));
    draw(entity, at, me ? ME : OTHERS);
  }

  private static void draw(Entity entity, Vec3 at, Creatures into) {
    float partial = Frame.partial(entity);
    float turn = Mth.lerp(partial, entity.yRotO, entity.getYRot());
    // Some mods don't use buffers at all, and nobody should see what they draw now
    Canvas.get("nobody", 1, 1, true).bindWrite(false);
    drawn = entity;
    try {
      // The game would add the flames of whoever burns, but fire throws no shadow
      var renderer = MC.getEntityRenderDispatcher().getRenderer(entity);
      Vec3 spot = at.add(renderer.getRenderOffset(entity, partial));
      PoseStack pose = new PoseStack();
      pose.translate(spot.x, spot.y, spot.z);
      int light = LightTexture.FULL_BRIGHT;
      Buffers.during(
        into,
        type -> type,
        buffers -> renderer.render(entity, turn, partial, pose, buffers, light)
      );
    } catch (RuntimeException | LinkageError error) {
      BROKEN.add(entity.getType());
      LeftTheGame.LOGGER.warn("No shadow for {}", entity.getType(), error);
    }
    drawn = null;
  }

  /**
   * After somebody is done, other mods can still add something, like a glow you see through walls.
   * That's no part of them, and you would even see your own from inside, so it shrinks to nothing
   */
  public static void onDrawn(RenderLivingEvent.Post<?, ?> event) {
    if (event.getEntity() != drawn) return;
    PoseStack pose = event.getPoseStack();
    int steps = 0;
    for (; !pose.clear(); steps++) pose.popPose();
    pose.scale(0, 0, 0);
    for (; steps > 0; steps--) pose.pushPose();
  }

  private void start() {
    spare.addAll(done);
    done.clear();
    parts.clear();
  }

  @Override
  public VertexConsumer getBuffer(RenderType type) {
    // Names, glints and lines don't throw shadows
    VertexFormat format = type.format();
    boolean solid =
      type.mode() == VertexFormat.Mode.QUADS &&
      format.contains(VertexFormatElement.UV0) &&
      format.contains(VertexFormatElement.NORMAL);
    return solid ? parts.computeIfAbsent(type, t -> skin()).building : NOTHING;
  }

  private Skin skin() {
    Skin skin = spare.isEmpty() ? new Skin() : spare.removeLast();
    skin.building = new BufferBuilder(
      skin.memory,
      VertexFormat.Mode.QUADS,
      DefaultVertexFormat.POSITION_TEX
    );
    return skin;
  }

  private void finish() {
    parts.forEach((type, skin) -> {
      MeshData mesh = skin.building.build();
      skin.building = null;
      if (mesh == null) {
        spare.add(skin);
        return;
      }
      type.setupRenderState();
      skin.texture = RenderSystem.getShaderTexture(0);
      type.clearRenderState();
      skin.faces.bind();
      skin.faces.upload(mesh);
      done.add(skin);
    });
  }

  /** They were measured from the camera, and the map might be looking from somewhere else */
  static void draw(ShaderInstance shader, Vec3 from, boolean me) {
    Vec3 moved = Frame.camera.subtract(from);
    shader.CHUNK_OFFSET.set((float) moved.x, (float) moved.y, (float) moved.z);
    shader.CHUNK_OFFSET.upload();
    RenderSystem.activeTexture(GL13.GL_TEXTURE0);
    OTHERS.draw();
    if (me) ME.draw();
  }

  private void draw() {
    for (Skin skin : done) {
      RenderSystem.bindTexture(skin.texture);
      skin.faces.bind();
      skin.faces.draw();
    }
  }

  private static final VertexConsumer NOTHING = new VertexConsumer() {
    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
      return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
      return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
      return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
      return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
      return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
      return this;
    }
  };
}
