package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.nexolith.leftthegame.Config;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/** The world as the sun, the moon and the lamps near you see it. What they can't see is in shadow */
final class Shadows {

  /** In pixels, the maps for the sun and the moon, and one side of what a lamp sees */
  private static int size, side;
  /** In blocks, each way from you. Sharp ones up close, and rough ones for everything else */
  static final float NEAR = 36,
    FAR = 144;
  /** The big map changes so little that it can take this many frames */
  private static final int SLICES = 8;
  private static final float DEEP = 250;
  /** From the middle of a piece of land to its corner */
  private static final float PIECE = 14;

  /** Lamps don't throw shadows any further than this */
  static final float LAMP_REACH = 24;
  /** In seconds, how long their shadows take to fade in or out */
  private static final float FADE = 0.25F;
  /** Where the lamp looks, and which way is up in that picture */
  private static final Vector3f[][] WAYS = {
    { new Vector3f(1, 0, 0), new Vector3f(0, 1, 0) },
    { new Vector3f(-1, 0, 0), new Vector3f(0, 1, 0) },
    { new Vector3f(0, 0, 1), new Vector3f(0, 1, 0) },
    { new Vector3f(0, 0, -1), new Vector3f(0, 1, 0) },
    { new Vector3f(0, 1, 0), new Vector3f(1, 0, 0) },
    { new Vector3f(0, -1, 0), new Vector3f(1, 0, 0) },
  };
  private static final int ALL = 63;

  private static final Minecraft MC = Minecraft.getInstance();

  /** What one map shows, and where you stood back then */
  private static final class View {

    final DepthMap map = new DepthMap(size, size);
    final Matrix4f matrix = new Matrix4f();
    final Vector3f light = new Vector3f();
    Vec3 from = Vec3.ZERO;

    void aim(float reach) {
      from = Frame.camera;
      light.set(Mood.get("Light"));
      Matrix4f turn = new Matrix4f()
        .setLookAt(light, new Vector3f(), new Vector3f(0.13F, 0.2F, 0.97F))
        .setTranslation(0, 0, 0);
      double pixel = (reach * 2) / size;
      // Measured from close by, or edges flicker while the light slowly turns
      Vector3d at = new Matrix4d(turn).transformPosition(
        new Vector3d(
          Mth.positiveModulo(from.x, 16),
          Mth.positiveModulo(from.y, 16),
          Mth.positiveModulo(from.z, 16)
        )
      );
      // Moves in whole pixels, so edges don't crawl when you walk
      float x = (float) (at.x - Math.floor(at.x / pixel) * pixel);
      float y = (float) (at.y - Math.floor(at.y / pixel) * pixel);
      matrix
        .setOrtho(-reach, reach, -reach, reach, -DEEP, DEEP)
        .translate(x, y, 0)
        .mul(turn);
      map.wipe();
    }

    boolean sees(Piece piece, float reach) {
      Vector3f at = middle(piece.at, from).mulPosition(matrix);
      float edge = 1 + PIECE / reach;
      return Math.abs(at.x) < edge && Math.abs(at.y) < edge;
    }

    /** For places measured from where you stand now */
    Matrix4f now() {
      Vec3 moved = Frame.camera.subtract(from);
      return new Matrix4f(matrix).translate(moved.toVector3f());
    }
  }

  /** What one lamp sees in all six directions. Most of the time nothing changes in there */
  private static final class Lookout {

    final int row;
    int index = -1;
    /** How much you see of its shadows */
    float shown;
    Object id;
    Vec3 at = Vec3.ZERO;
    float close;
    /** One bit for each side that has to be drawn again, and that had a creature in it */
    int old, busy;

    Lookout(int row) {
      this.row = row;
    }

    boolean has(List<Lamps.Shining> lamps, int i) {
      return i >= 0 && lamps.get(i).id().equals(id);
    }
  }

  private static View near, far, next;
  private static int slice, frame;
  private static DepthMap lampMap;
  private static final Lookout[] LOOKOUTS = { new Lookout(0), new Lookout(1) };
  /** When the last frame was */
  private static long before;

  static void draw(List<Lamps.Shining> lamps) {
    int wanted = Config.low() ? 1024 : 2048;
    if (size != wanted) make(wanted);
    RenderSystem.enableDepthTest();
    RenderSystem.depthFunc(GL11.GL_LEQUAL);
    RenderSystem.disableBlend();
    RenderSystem.disableCull();
    float[] light = Mood.get("LightColor");
    if (light[0] + light[1] + light[2] > 0) {
      // One frame this, one frame that is enough for a weaker PC
      boolean turns = Config.low() && far.light.lengthSquared() > 0;
      frame++;
      if (!turns || (frame & 1) == 0) near();
      if (!turns || (frame & 1) == 1) far();
    }
    lamps(lamps);
    VertexBuffer.unbind();
    RenderSystem.enableCull();
  }

  /** Gives the graphics card its memory back */
  static void free() {
    if (near == null) return;
    for (View view : List.of(near, far, next)) view.map.destroyBuffers();
    lampMap.destroyBuffers();
    for (Lookout lookout : LOOKOUTS) lookout.id = null;
    near = far = next = null;
    size = 0;
  }

  private static void make(int wanted) {
    free();
    size = wanted;
    side = wanted / 2;
    near = new View();
    far = new View();
    next = new View();
    lampMap = new DepthMap(side * 3, side * 4);
  }

  private static ShaderInstance start(Matrix4f view, Matrix4f projection) {
    ShaderInstance shader = Shaders.get("shadow");
    RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
    shader.setDefaultUniforms(
      VertexFormat.Mode.QUADS,
      view,
      projection,
      MC.getWindow()
    );
    shader.apply();
    return shader;
  }

  private static void near() {
    near.aim(NEAR);
    ShaderInstance shader = start(new Matrix4f(), near.matrix);
    for (Piece piece : Land.pieces()) {
      if (piece.open == null || !near.sees(piece, NEAR)) continue;
      Land.draw(shader, piece, near.from, false);
    }
    Creatures.draw(shader, near.from, true);
    shader.clear();
  }

  private static void far() {
    Vector3f light = new Vector3f(Mood.get("Light"));
    // Right after a jump the old one is useless
    boolean fresh =
      far.light.dot(light) < 0.998F || far.from.distanceTo(Frame.camera) > 40;
    if (fresh) slice = 0;
    do {
      if (slice == 0) next.aim(FAR);
      next.map.bindWrite(true);
      ShaderInstance shader = start(new Matrix4f(), next.matrix);
      for (Piece piece : Land.pieces()) {
        if (piece.open == null || slice(piece.at) != slice) continue;
        if (next.sees(piece, FAR)) Land.draw(shader, piece, next.from, false);
      }
      slice = (slice + 1) % SLICES;
      if (slice == 0) Creatures.draw(shader, next.from, true);
      shader.clear();
    } while (fresh && slice != 0);
    if (slice != 0) return;
    View done = next;
    next = far;
    far = done;
  }

  private static int slice(SectionPos at) {
    return (at.x() + at.y() * 3 + at.z() * 5) & (SLICES - 1);
  }

  private static void lamps(List<Lamps.Shining> lamps) {
    pick(lamps);
    for (Lookout lookout : LOOKOUTS) if (lookout.index >= 0) look(lookout);
  }

  /** The two that matter most get shadows */
  private static void pick(List<Lamps.Shining> lamps) {
    long now = Util.getMillis();
    float time = Math.min((now - before) / 1000F, 0.1F) / FADE;
    before = now;
    int one = best(lamps, -1);
    int two = Config.low() ? -1 : best(lamps, one);
    // Whoever had a lamp before keeps it, or both would have to start over
    boolean swap = LOOKOUTS[0].has(lamps, two) || LOOKOUTS[1].has(lamps, one);
    turn(LOOKOUTS[0], lamps, swap ? two : one, time);
    turn(LOOKOUTS[1], lamps, swap ? one : two, time);
  }

  private static int best(List<Lamps.Shining> lamps, int taken) {
    int best = -1;
    float most = 0.002F;
    for (int i = 0; i < lamps.size(); i++) {
      if (i == taken) continue;
      Vector4f lamp = lamps.get(i).packed();
      float gap = lamp.x * lamp.x + lamp.y * lamp.y + lamp.z * lamp.z;
      float score = Mth.frac(lamp.w) / (1 + gap);
      // Every flame flickers a bit, and that alone must not decide it
      boolean had = LOOKOUTS[0].has(lamps, i) || LOOKOUTS[1].has(lamps, i);
      if (had) score *= 1.5F;
      if (score <= most) continue;
      most = score;
      best = i;
    }
    return best;
  }

  private static void turn(
    Lookout lookout,
    List<Lamps.Shining> lamps,
    int wanted,
    float time
  ) {
    lookout.index = -1;
    for (int i = 0; i < lamps.size(); i++) {
      if (lookout.has(lamps, i)) lookout.index = i;
    }
    boolean stays = lookout.index == wanted;
    lookout.shown = Mth.clamp(lookout.shown + (stays ? time : -time), 0, 1);
    // The old shadows have to be gone first
    if (lookout.index < 0 || lookout.shown == 0) {
      lookout.index = wanted;
      lookout.shown = 0;
    }
    if (lookout.index < 0) lookout.id = null;
    else aim(lookout, lamps.get(lookout.index));
  }

  private static void aim(Lookout lookout, Lamps.Shining lamp) {
    Vector4f to = lamp.packed();
    Vec3 at = Frame.camera.add(to.x, to.y, to.z);
    boolean moved =
      !lamp.id().equals(lookout.id) || at.distanceToSqr(lookout.at) > 1e-4;
    if (moved) lookout.old = ALL;
    lookout.id = lamp.id();
    lookout.at = at;
    lookout.close = lamp.close();
    for (SectionPos changed : Land.CHANGED) {
      Vector3f middle = middle(changed, at);
      if (middle.length() < LAMP_REACH + PIECE) lookout.old = ALL;
    }
  }

  private static void look(Lookout lookout) {
    int busy = 0;
    boolean mine = MC.player.getEyePosition().distanceTo(lookout.at) > 1.6;
    for (Creatures.Ball ball : Creatures.BALLS) {
      if (ball.me() && !mine) continue;
      Vec3 world = ball.at().add(Frame.camera);
      Vector3f at = world.subtract(lookout.at).toVector3f();
      for (int way = 0; way < 6; way++) {
        if (reaches(at, ball.size(), way)) busy |= 1 << way;
      }
    }
    int draw = 0;
    for (int way = 0; way < 6; way++) {
      boolean needed = ((lookout.old | busy | lookout.busy) & (1 << way)) != 0;
      if (needed && visible(lookout.at, way)) draw |= 1 << way;
    }
    // What's out of view can wait until you turn around
    lookout.old = (lookout.old | lookout.busy) & ~draw;
    lookout.busy = busy;
    if (draw == 0) return;
    Matrix4f wide = new Matrix4f().setPerspective(
      Mth.HALF_PI,
      1,
      lookout.close,
      LAMP_REACH
    );
    lampMap.bindWrite(false);
    for (int way = 0; way < 6; way++) {
      if ((draw & (1 << way)) != 0) look(lookout, way, wide, mine);
    }
  }

  private static void look(
    Lookout lookout,
    int way,
    Matrix4f wide,
    boolean mine
  ) {
    int x = (way % 3) * side;
    int y = (way / 3 + lookout.row * 2) * side;
    RenderSystem.enableScissor(x, y, side, side);
    RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, false);
    RenderSystem.disableScissor();
    GlStateManager._viewport(x, y, side, side);
    ShaderInstance shader = start(turned(way), wide);
    for (Piece piece : Land.pieces()) {
      if (!piece.near || (piece.open == null && piece.dark == null)) continue;
      if (!reaches(middle(piece.at, lookout.at), PIECE, way)) continue;
      Land.draw(shader, piece, lookout.at, true);
    }
    Creatures.draw(shader, lookout.at, mine);
    shader.clear();
  }

  private static Matrix4f turned(int way) {
    Vector3f d = WAYS[way][0];
    Vector3f u = WAYS[way][1];
    Vector3f r = new Vector3f(d).cross(u);
    return new Matrix4f(
      r.x,
      u.x,
      -d.x,
      0,
      r.y,
      u.y,
      -d.y,
      0,
      r.z,
      u.z,
      -d.z,
      0,
      0,
      0,
      0,
      1
    );
  }

  /** Whether something round touches what the lamp sees that way */
  private static boolean reaches(Vector3f at, float wide, int way) {
    Vector3f d = WAYS[way][0];
    Vector3f u = WAYS[way][1];
    float ahead = at.dot(d);
    float up = Math.abs(at.dot(u));
    float right = Math.abs(at.dot(new Vector3f(d).cross(u)));
    if (ahead < -wide || ahead > LAMP_REACH + wide) return false;
    return Math.max(up, right) < ahead + wide * Mth.SQRT_OF_TWO;
  }

  /** If all corners of it are off the same edge of the screen, nobody can see that side */
  private static boolean visible(Vec3 lamp, int way) {
    Vector3f from = lamp.subtract(Frame.camera).toVector3f();
    Vector3f d = WAYS[way][0];
    Vector3f u = WAYS[way][1];
    Vector3f r = new Vector3f(d).cross(u);
    int off = 31;
    for (int corner = 0; corner < 5; corner++) {
      Vector3f p = new Vector3f(from);
      if (corner > 0) {
        p.fma(LAMP_REACH, d);
        p.fma((corner & 1) == 0 ? LAMP_REACH : -LAMP_REACH, u);
        p.fma(corner < 3 ? LAMP_REACH : -LAMP_REACH, r);
      }
      Vector4f c = new Vector4f(p, 1).mul(Frame.VIEW);
      int out = 0;
      if (c.x < -c.w) out |= 1;
      if (c.x > c.w) out |= 2;
      if (c.y < -c.w) out |= 4;
      if (c.y > c.w) out |= 8;
      if (c.w < 0) out |= 16;
      off &= out;
    }
    return off == 0;
  }

  private static Vector3f middle(SectionPos at, Vec3 from) {
    return new Vector3f(
      (float) (at.minBlockX() + 8 - from.x),
      (float) (at.minBlockY() + 8 - from.y),
      (float) (at.minBlockZ() + 8 - from.z)
    );
  }

  static void fill(ShaderInstance shader) {
    if (near == null) return;
    shader.setSampler("NearSampler", near.map.getDepthTextureId());
    shader.setSampler("FarSampler", far.map.getDepthTextureId());
    shader.setSampler("LampSampler", lampMap.getDepthTextureId());
    shader.safeGetUniform("NearMat").set(near.now());
    shader.safeGetUniform("FarMat").set(far.now());
    shader.safeGetUniform("Reach").set(NEAR, FAR);
    // Its number, and behind the point how much you see of its shadows
    shader
      .safeGetUniform("Lookouts")
      .set(
        LOOKOUTS[0].index + LOOKOUTS[0].shown * 0.9F,
        LOOKOUTS[1].index + LOOKOUTS[1].shown * 0.9F,
        LOOKOUTS[0].close,
        LOOKOUTS[1].close
      );
  }
}
