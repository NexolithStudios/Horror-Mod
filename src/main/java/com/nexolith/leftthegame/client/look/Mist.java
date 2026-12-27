package com.nexolith.leftthegame.client.look;

import com.nexolith.leftthegame.Config;
import com.nexolith.leftthegame.Look;
import com.nexolith.leftthegame.fake.FakePeople;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

/** Fog that gets worse with every friend who dies, and on some nights hides everything */
public final class Mist {

  // At night, at sunset and by day
  private static final int[] NEAR = { 0x131B26, 0x2B180B, 0x292D2D };
  private static final int[] FAR = { 0x6182A3, 0xA86E36, 0x949C99 };
  private static final int[] LIGHT = { 0x99B5D6, 0xFF9E4D, 0xFAF0D6 };
  /** How much of what you see gets lost with every block when it's as thick as it gets */
  private static final float THICK = 0.056F;
  /** How much of it comes with a boss that asks for some */
  private static final float BOSS = 0.4F;

  private static final Minecraft MC = Minecraft.getInstance();

  private static float fog, full, strength;
  /** The same, but for other mods. Some have haunted forests, or bosses that bring their own fog */
  private static float theirs, asked;
  /** 1 under open sky, 0 deep in a cave */
  private static float open = 1;

  /** Slow enough that nobody sees it change, unless they just got here */
  static void tick(boolean arrived) {
    BlockPos eye = BlockPos.containing(MC.player.getEyePosition());
    float sky = MC.level.getBrightness(LightLayer.SKY, eye) / 5F;
    open += (Math.min(sky, 1) - open) * (arrived ? 1 : 0.05F);
    fog += (Look.current.fog() - fog) * (arrived ? 1 : 0.03F);
    boolean boss = MC.gui.getBossOverlay().shouldCreateWorldFog();
    float wanted = Math.max(asked, boss ? BOSS : 0);
    theirs = arrived ? 0 : theirs + (wanted - theirs) * 0.02F;
    // On a foggy night all of it is there, no matter how few are dead
    float much = Math.min(thick() * 2.5F, 1);
    full += (much - full) * (arrived ? 1 : 0.01F);
    if (strength > 0) FogLamps.tick(MC.player);
  }

  /** The next world knows nothing about this one */
  static void forget() {
    asked = 0;
    FogLamps.clear();
  }

  /** 1 when you can't see your own house */
  static float thick() {
    return Math.max(fog, theirs);
  }

  /** Another mod wants everything to disappear between these two distances */
  static void ask(float near, float far) {
    float dense = 2 / (Math.max(near, 0) + Math.max(far, 1));
    // Fog that starts to hide things where your view ends anyway doesn't count
    float usual = Math.min(2 / MC.gameRenderer.getRenderDistance(), THICK / 2);
    asked = Mth.clamp((dense - usual) / (THICK - usual), 0, 1);
  }

  /** Once a frame, when everything else about it is known. `lit` is how much of the moon you see */
  static void aim(float partial, float dead, float lit, float wither) {
    float height = Mth.cos(MC.level.getSunAngle(partial));
    float day = Mth.clamp((height - 0.18F) / 0.25F, 0, 1);
    float night = Mth.clamp((-height - 0.02F) / 0.16F, 0, 1);
    float dark = 1 - day * open;
    float moon = Mth.lerp(night, 1, 0.3F + 0.7F * lit);
    // The light dims in the rain, and while the sun and moon trade places
    float shine = moon * (1 - 0.8F * MC.level.getRainLevel(partial));
    shine *= Mth.clamp(Math.abs(height + 0.037F) * 10, 0, 1);
    float much = Config.FOG.get() / 100F;
    float thin = 0.005F + 0.009F * dark * open;
    float density = Mth.lerp(thick(), thin, THICK) * much;
    Mood.put("Density", density);
    Mood.put("Dust", Mood.get("Dust")[0] * much);
    Mood.put("Open", open);
    Mood.put("Dark", dark);
    strength = Math.max(dead / FakePeople.REGULARS, full);
    float here = hidden() ? 0 : strength * seen();
    Mood.put("Strength", here);
    float hides = Mood.smooth(0.008F, 0.045F, density) * here;
    Mood.put("Fog", hides);
    soften(hides);
    color("NearColor", NEAR, day, night, wither);
    color("FarColor", FAR, day, night, moon * wither);
    color("RayColor", LIGHT, day, night, shine * wither);
  }

  /** In thick fog the light comes from everywhere, so nothing throws a hard shadow */
  private static void soften(float hides) {
    float[] light = Mood.get("LightColor").clone();
    float[] sky = Mood.get("SkyLight").clone();
    for (int i = 0; i < 3; i++) {
      sky[i] += 0.35F * light[i] * hides;
      light[i] *= 1 - hides;
    }
    Mood.put("LightColor", light);
    Mood.put("SkyLight", sky);
  }

  /** Water, blindness and the darkness of a Warden already hide everything */
  private static boolean hidden() {
    var camera = MC.gameRenderer.getMainCamera();
    return camera.getFluidInCamera() != FogType.NONE || Frame.blind(camera);
  }

  private static float seen() {
    return 1 - Mood.get("Shut")[2];
  }

  private static void color(
    String name,
    int[] colors,
    float day,
    float night,
    float times
  ) {
    // Some nights have fog of another color
    float[] tint = Mood.get("FogTint");
    Vec3 color = Vec3.fromRGB24(colors[1])
      .lerp(Vec3.fromRGB24(colors[2]), day)
      .lerp(Vec3.fromRGB24(colors[0]), night)
      .multiply(tint[0], tint[1], tint[2])
      .scale(times);
    Mood.put(name, (float) color.x, (float) color.y, (float) color.z);
  }
}
