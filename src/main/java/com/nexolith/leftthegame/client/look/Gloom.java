package com.nexolith.leftthegame.client.look;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;

/** How bright it is, for every mix of sky light and torch light */
public final class Gloom {

  private static final Minecraft MC = Minecraft.getInstance();
  /** How fast torch light gets darker with distance */
  private static final float TORCH_FALL = 2.8F;
  /** The same for the sky. With every death less of it reaches into rooms */
  private static float skyFall;
  /** By day the sun also bounces off floors and walls, less and less with every death */
  private static float bounce;

  /** What the brightness slider does. Below 1 is brighter */
  private static float curve = 1;
  private static float dark, vision, pulse;
  /** Whether the table was last filled for a camera or a mirror of another mod */
  private static boolean foreign;

  static void tick(float darkness) {
    dark = darkness;
    skyFall = Mth.lerp(dark, 1.8F, 4.5F);
    // The slider helps less with every death, and in the end not at all
    float slider = MC.options.gamma().get().floatValue() - 0.5F;
    curve = (float) Math.pow(2, -1.4 * slider * (1 - dark));
    LocalPlayer me = MC.player;
    vision = 0;
    if (me.hasEffect(MobEffects.CONDUIT_POWER)) vision = me.getWaterVision();
    if (me.hasEffect(MobEffects.NIGHT_VISION)) {
      vision = GameRenderer.getNightVisionScale(me, 1);
    }
    var fear = me.getEffect(MobEffects.DARKNESS);
    pulse =
      fear == null
        ? 0
        : 0.45F *
          fear.getBlendFactor(me, 1) *
          MC.options.darknessEffectScale().get().floatValue() *
          Math.max(Mth.cos(me.tickCount * Mth.PI * 0.025F), 0);
  }

  /** Nights start out normal and end up so dark that you need a torch */
  static void shade(float night, float late) {
    float sky = Mth.lerp(night, Mth.lerp(dark, 1, 0.85F), late);
    float[] light = Mood.get("SkyLight").clone();
    for (int i = 0; i < 3; i++) light[i] *= sky;
    Mood.put("SkyLight", light);
    float[] cave = Mood.get("CaveLight").clone();
    for (int i = 0; i < 3; i++) cave[i] *= (1 - dark) * (1 - dark);
    Mood.put("CaveLight", cave);
    bounce = 0.9F * (1 - night) * (1 - dark);
  }

  /**
   * Blindness and the darkness of a Warden: from where to where the world disappears, and how black
   * it is behind that. They reach as far as in the normal game, but come closer more evenly
   */
  static void close(float partial) {
    LocalPlayer me = MC.player;
    float fear = 0,
      blind = 0;
    var effect = me.getEffect(MobEffects.DARKNESS);
    if (effect != null) fear = effect.getBlendFactor(me, partial);
    effect = me.getEffect(MobEffects.BLINDNESS);
    if (effect != null) {
      float left = (effect.getDuration() - partial) / 20;
      blind = effect.isInfiniteDuration() ? 1 : Mth.clamp(left, 0, 1);
    }
    float far = Math.min(MC.gameRenderer.getRenderDistance(), 400);
    // With both at once the one that hides more counts, so neither ends with a jump
    double seen = Math.min(Math.pow(15 / far, fear), Math.pow(5 / far, blind));
    float end = far * (float) seen;
    float start = end * Mth.lerp(blind, 0.75F, 0.25F);
    float much = Math.max(fear, blind);
    Mood.put("Shut", start, end, much * (2 - much));
    // All light has to get weaker with every heartbeat, not only the game's own
    Mood.put("Beat", (float) Math.pow(1 - pulse, 2.2));
  }

  /** Red, green or blue, before the brightness slider */
  static float light(int color, float torch, float sky) {
    // Strongest a few blocks behind a window or a door
    float bounced = bounce * fall(sky, 2) * (1 - sky / 15);
    return (
      Mood.get("SkyLight")[color] * fall(sky, skyFall) +
      Mood.get("LightColor")[color] * bounced +
      Mood.get("TorchLight")[color] * fall(torch, TORCH_FALL) +
      Mood.get("CaveLight")[color]
    );
  }

  private static float fall(float level, float speed) {
    return (float) Math.pow(level / 15, speed);
  }

  /** Mirrors get the game's own table, so it has to be filled again before and after them */
  public static boolean turns() {
    boolean before = foreign;
    foreign = Film.foreign();
    return foreign != before;
  }

  /** One color of the game's light table. Both lights go from 0 to 15 */
  public static int at(int torch, int sky, int game, float flicker) {
    // The inventory uses the very brightest one, so that has to stay white
    boolean white = torch == 15 && sky == 15;
    if (!Mood.on() || foreign || white) return game;
    int color = 0xFF;
    for (int i = 2; i >= 0; i--) {
      float light = light(i, torch * (1 + 0.1F * flicker), sky);
      light = Math.max(light, 0.6F * Omens.bolt() * fall(sky, skyFall));
      float shown = (float) Math.pow(light, curve / 2.2F);
      shown = Mth.lerp(vision, shown, Math.max(shown, 0.75F)) - pulse;
      color = (color << 8) | (int) (Mth.clamp(shown, 0, 1) * 255);
    }
    return color;
  }
}
