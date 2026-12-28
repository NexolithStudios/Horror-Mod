package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.nexolith.leftthegame.Config;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Everything above you. Replaces the game's own sky and clouds */
public final class Sky {

  /** Clouds get painted onto a dome in 4 by 4 pieces, one at a time, so they cost very little */
  private static final int ROW = 4,
    PIECES = ROW * ROW;
  /** Nobody needs more pieces a second than this */
  private static final int RATE = 75;
  /** In blocks. The clouds' shader divides by the same number */
  private static final float WIDE = 173;

  private static final Minecraft MC = Minecraft.getInstance();
  /** The two finished domes fade into each other while the third one gets painted */
  private static Dome old = new Dome("dome1");
  private static Dome ready = new Dome("dome2");
  private static Dome next = new Dome("dome3");
  private static ShaderInstance painter;
  private static Object world;
  private static int size, piece, painted;
  private static long last;

  /** One finished dome, and where everything was when it got started */
  private static final class Dome {

    final String name;
    Vec3 from = Vec3.ZERO;
    Vector3f wind = new Vector3f();

    Dome(String name) {
      this.name = name;
    }

    RenderTarget picture() {
      return Canvas.get(name, size, size);
    }

    /** How far everything moved since */
    Vector3f shift(Vec3 to, Vector3f air) {
      Vector3f moved = to.subtract(from).toVector3f();
      return moved.add((air.x - wind.x) * WIDE, 0, (air.y - wind.y) * WIDE);
    }
  }

  /** For the mixins that turn off the game's own sky and clouds */
  public static boolean ours() {
    var camera = MC.gameRenderer.getMainCamera();
    return Mood.on() && !Film.foreign() && !Frame.blind(camera);
  }

  public static void onStage(RenderLevelStageEvent event) {
    if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
    if (!Film.drawing()) return;
    Frame.begin(event);
    Mood.aim(Frame.partial);
    if (!ours()) return;
    paint();
    draw();
  }

  private static void draw() {
    RenderTarget main = MC.getMainRenderTarget();
    RenderTarget sky = Canvas.get("sky", main.width, main.height);
    float angle = MC.level.getSunAngle(Frame.partial);
    float lean = 55 * Mth.DEG_TO_RAD;
    Matrix4f turn = new Matrix4f().rotateZ(-angle).rotateX(-lean);
    Shaders.draw("sky", sky, shader -> {
      fill(shader);
      shader.safeGetUniform("Wind").set(wind());
      shader.safeGetUniform("Turn").set(turn);
      Omens.fill(shader);
    });
    Canvas.copy(sky, main, false);
    main.bindWrite(true);
  }

  /** What it takes to look at the clouds */
  static void fill(ShaderInstance shader) {
    Vec3 from = below(Frame.camera);
    Vector3f air = wind();
    shader.setSampler("OldSampler", old.picture());
    shader.setSampler("NewSampler", ready.picture());
    shader.safeGetUniform("OldShift").set(old.shift(from, air));
    shader.safeGetUniform("NewShift").set(ready.shift(from, air));
    shader.safeGetUniform("Age").set(piece / (float) PIECES);
    shader.safeGetUniform("CloudCam").set(Frame.place(from));
  }

  /** The next one gets painted all at once again */
  static void forget() {
    world = null;
  }

  private static void paint() {
    // Right after you arrive all of it has to be there at once
    int wanted = Config.low() ? 1024 : 1536;
    boolean fresh = world != MC.level || painter != Shaders.get("clouds");
    fresh |= size != wanted;
    fresh |= ready.from.distanceToSqr(below(Frame.camera)) > 200 * 200;
    if (fresh) piece = 0;
    size = wanted;
    world = MC.level;
    painter = Shaders.get("clouds");
    long now = Util.getMillis();
    if (now - last < 1000 / RATE && !fresh) return;
    last = now;
    // Has to exist before we limit where we paint, or only a part of it starts out empty
    ready.picture();
    do {
      int part = size / ROW;
      RenderSystem.enableScissor(
        (piece % ROW) * part,
        (piece / ROW) * part,
        part,
        part
      );
      if (piece == 0) start(fresh);
      else Shaders.again("clouds", next.picture());
      RenderSystem.disableScissor();
      piece = (piece + 1) % PIECES;
    } while (fresh && piece != 0);
    if (piece != 0) return;
    Dome done = next;
    next = old;
    old = ready;
    ready = done;
    if (!fresh) return;
    Canvas.copy(ready.picture(), old.picture(), false);
    old.from = ready.from;
    old.wind = ready.wind;
  }

  /** Every piece of a dome has to show the same moment, so everything gets set once */
  private static void start(boolean fresh) {
    next.from = below(Frame.camera);
    next.wind = wind();
    painted++;
    Shaders.draw("clouds", next.picture(), shader -> {
      shader.setSampler("BeforeSampler", ready.picture());
      shader.safeGetUniform("Shift").set(ready.shift(next.from, next.wind));
      shader.safeGetUniform("Keep").set(fresh ? 0 : 0.65F);
      shader.safeGetUniform("Seed").set((painted * 0.618F) % 1);
      shader.safeGetUniform("Steps").set(Config.low() ? 26F : 48F);
      shader.safeGetUniform("CloudCam").set(Frame.place(next.from));
      shader.safeGetUniform("Wind").set(next.wind);
    });
  }

  /** You can never fly up into them */
  private static Vec3 below(Vec3 camera) {
    double top = Mood.get("Base")[0] - 60;
    return new Vec3(camera.x, Math.min(camera.y, top), camera.z);
  }

  /** Blows in a huge slow circle, so it never has to jump back to the start */
  private static Vector3f wind() {
    double angle = Frame.age * 4.3e-5;
    return new Vector3f(
      (float) (Math.cos(angle) * 150),
      (float) (Math.sin(angle) * 150),
      (float) (Math.sin(Frame.age * 0.001) * 20)
    );
  }

  /** Our own light takes care of the distance, so the game's fog moves out of the way */
  public static void onFog(ViewportEvent.RenderFog event) {
    if (!ours()) return;
    if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
    // Fog of another mod turns into ours, or it would look like paint on everything.
    // Under water you can't see any, but it should still be there when you come up again
    if (event.getType() == FogType.NONE) {
      boolean theirs = event.isCanceled();
      float far = theirs ? event.getFarPlaneDistance() : Float.MAX_VALUE;
      Mist.ask(event.getNearPlaneDistance(), far);
    }
    event.setNearPlaneDistance(90000);
    event.setFarPlaneDistance(100000);
    event.setCanceled(true);
  }

  public static void onFogColor(ViewportEvent.ComputeFogColor event) {
    if (!ours()) return;
    if (event.getCamera().getFluidInCamera() != FogType.NONE) return;
    float[] color = Mood.get("Horizon");
    event.setRed((float) Math.pow(color[0], 1 / 2.2));
    event.setGreen((float) Math.pow(color[1], 1 / 2.2));
    event.setBlue((float) Math.pow(color[2], 1 / 2.2));
  }
}
