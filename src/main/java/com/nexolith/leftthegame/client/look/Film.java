package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.nexolith.leftthegame.Config;
import net.minecraft.client.Minecraft;

/** Lets the world be brighter than white, then squeezes it into what a screen can show, like film */
public final class Film {

  /** How often the glow gets halved. More makes it wider */
  private static final int HALVES = 6;

  private static final Minecraft MC = Minecraft.getInstance();

  private static boolean drawing;
  /** How many worlds are being drawn right now, not counting the one you see */
  private static int others;
  /** The game's own picture while we borrow it, and what it was painting on before */
  private static RenderTarget borrowed;
  private static int before;

  /** The game's own picture cuts off at white, so the world gets painted on one of ours */
  public static void expose() {
    giveBack();
    // The next one is yours
    others = -1;
    drawing = Mood.on();
    if (!drawing) return;
    borrowed = MC.getMainRenderTarget();
    before = borrowed.getColorTextureId();
    Canvas world = Canvas.get("world", borrowed.width, borrowed.height);
    Canvas.swap(borrowed, world.getColorTextureId());
  }

  public static void begin() {
    others++;
  }

  public static void end() {
    others--;
    // It may have been in the middle of yours, and that one goes on with our look
    if (others == 0) Light.goOn();
  }

  /** What a camera or a mirror of another mod shows keeps the game's own look */
  static boolean foreign() {
    return others > 0;
  }

  /** Fabulous graphics also wants to put the picture together, so it has to rest while we do */
  public static boolean drawing() {
    return drawing && !foreign();
  }

  static void giveBack() {
    if (borrowed != null) Canvas.swap(borrowed, before);
    borrowed = null;
  }

  public static void giveBack(RenderTarget gone) {
    if (gone == borrowed) giveBack();
  }

  /** Runs once the world and your hand are done, but before the HUD */
  public static void develop() {
    others = 0;
    drawing = false;
    if (borrowed == null) return;
    RenderTarget main = borrowed;
    RenderTarget glow = glow(main);
    RenderTarget done = Canvas.get("done", main.width, main.height);
    Shaders.draw("finish", done, shader -> {
      shader.setSampler("GlowSampler", glow);
      shader.setSampler("MistSampler", Light.misty(main));
      shader.safeGetUniform("Grain").set(Config.GRAIN.get() / 100F);
    });
    giveBack();
    Canvas.copy(done, main, false);
    main.bindWrite(true);
  }

  /** Smaller and smaller, then back up again, adding every size on the way */
  private static RenderTarget glow(RenderTarget main) {
    RenderTarget from = main;
    for (int i = 1; i <= HALVES; i++) {
      RenderTarget big = from;
      RenderTarget small = half("down", main, i);
      float first = i == 1 ? 1 : 0;
      Shaders.draw("shrink", small, shader -> {
        shader.setSampler("SceneSampler", big);
        shader.safeGetUniform("First").set(first);
      });
      from = small;
    }
    for (int i = HALVES - 1; i > 0; i--) {
      RenderTarget small = from;
      RenderTarget same = half("down", main, i);
      RenderTarget big = half("up", main, i);
      Shaders.draw("grow", big, shader -> {
        shader.setSampler("SmallSampler", small);
        shader.setSampler("SameSampler", same);
      });
      from = big;
    }
    return from;
  }

  private static RenderTarget half(String way, RenderTarget main, int times) {
    return Canvas.get(way + times, main.width >> times, main.height >> times);
  }
}
