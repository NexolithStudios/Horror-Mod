package com.nexolith.leftthegame.client.look;

import com.nexolith.leftthegame.Config;
import com.nexolith.leftthegame.Look;
import com.nexolith.leftthegame.Omen;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

/** What the world should look like right now, by time, weather and how many friends are gone */
public final class Mood {

  // From nobody dead to all five
  private static final float[] GROWN = { 0.85F, 0.9F, 1, 1.25F, 1.6F, 3.1F };
  private static final float[] GREY = { 0, 0.15F, 0.35F, 0.8F, 1, 1 };
  private static final float[] DARK = { 0, 0.2F, 0.4F, 0.6F, 0.8F, 1 };
  /** The moon grows, but less and less of its light gets down to you */
  private static final float[] MOONLIT = { 1.1F, 0.9F, 0.7F, 0.5F, 0.3F, 0.6F };
  private static final float[] SKYLIT = { 1.1F, 0.9F, 0.7F, 0.5F, 0.3F, 0.28F };
  /** From the second death on the clouds close in */
  private static final float[] CLOSED = { 0, 0, 0.1F, 0.16F, 0.22F, 0 };
  /** How much of what you see gets lost with every block, on foggy nights */
  private static final float THICK = 0.056F;
  /** How much of our fog comes with a boss that asks for some */
  private static final float BOSS = 0.4F;
  /** The moon stops changing its shape, it just stays full */
  private static final float STUCK = 2.5F;

  private static final Minecraft MC = Minecraft.getInstance();

  /** Every value the shaders ask for, by its name in there */
  private static final Map<String, float[]> NOW = new HashMap<>();
  /** As long as the sun is up, and once it's gone */
  private static Map<String, float[]> sunny = Map.of();
  private static Map<String, float[]> moony = Map.of();
  private static final Vector3f SUN = new Vector3f();
  private static final Vector3f MOON = new Vector3f();
  /** Where the five stars stand, high in the north */
  private static final Vector3f HAND = new Vector3f(0, 0.62F, -1).normalize();

  private static boolean on;
  /** What the server told us last, one tick ago */
  private static Look known = Look.NONE;
  private static float dead;
  /** 1 in the middle of the night */
  private static float night;
  private static float rain;
  /** The same, but only where it's rain and not snow or nothing at all */
  private static float drops;
  private static float storm;
  /** How wet the ground is. It takes a while to dry */
  private static float wet;
  /** 1 on the nights when you can't see your own house */
  private static float fog;
  /** The same, but for other mods. Some have haunted forests, or bosses that bring their own fog */
  private static float theirs, asked;

  /** Everything of ours stays out of the way unless this says so */
  public static boolean on() {
    return on && Shaders.ready();
  }

  public static void onTick(ClientTickEvent.Post event) {
    boolean before = on;
    on = MC.level != null && MC.player != null && allowed();
    Others.hideClouds(on);
    if (MC.level == null) {
      // The next world knows nothing about this one
      Look.current = Look.NONE;
      Omen.asked = null;
      asked = 0;
    }
    if (!on) return;
    Frame.tick(!before);
    // Slow enough that nobody sees it change, unless they just got here or only heard of it now
    boolean arrived =
      !before || MC.player.tickCount < 40 || known == Look.NONE;
    known = Look.current;
    dead += (Look.current.dead() - dead) * (arrived ? 1 : 0.01F);
    rain = MC.level.getRainLevel(1);
    storm = MC.level.getThunderLevel(1);
    float falling = rains() ? rain : 0;
    drops += (falling - drops) * (arrived ? 1 : 0.1F);
    wet += (falling - wet) * (arrived ? 1 : 0.008F);
    Waters.tick(arrived);

    float height = Mth.cos(MC.level.getSunAngle(1));
    // Rolls in with the evening and leaves with the sun
    float thick = Look.current.fog() * smooth(0.35F, -0.05F, height);
    fog += (thick - fog) * (arrived ? 1 : 0.003F);
    boolean boss = MC.gui.getBossOverlay().shouldCreateWorldFog();
    float wanted = Math.max(asked, boss ? BOSS : 0);
    theirs = arrived ? 0 : theirs + (wanted - theirs) * 0.02F;
    float day = smooth(0.15F, 0.45F, height);
    night = smooth(-0.08F, -0.28F, height);
    Map<String, float[]> tonight = Looks.get(Look.current.night().file);
    boolean unseen = arrived || night == 0 || moony.isEmpty();
    moony = Looks.mix(moony, tonight, unseen ? 1 : 0.01F);
    float grey = at(GREY, dead);
    sunny = Looks.mix(
      Looks.mix(Looks.get("dusk"), Looks.get("dead_dusk"), grey),
      Looks.mix(Looks.get("day"), Looks.get("dead_day"), grey),
      day
    );
    Gloom.tick(at(DARK, dead));
    boolean clear = night == 1 && rain == 0 && fog() < 0.2F && dead > 0.5F;
    Omens.tick(clear, dead);
    aim(1);
  }

  private static float fog() {
    return Math.max(fog, theirs);
  }

  /** Another mod wants everything to disappear between these two distances */
  static void ask(float near, float far) {
    float dense = 2 / (Math.max(near, 0) + Math.max(far, 1));
    // Fog that starts to hide things where your view ends anyway doesn't count
    float usual = Math.min(2 / MC.gameRenderer.getRenderDistance(), THICK / 2);
    asked = Mth.clamp((dense - usual) / (THICK - usual), 0, 1);
  }

  /** In a desert or up in the snow the ground stays dry */
  private static boolean rains() {
    BlockPos here = MC.player.blockPosition();
    Biome biome = MC.level.getBiome(here).value();
    return biome.getPrecipitationAt(here) == Biome.Precipitation.RAIN;
  }

  /** The Nether, the End, shader packs and places that never get dark keep their own look */
  private static boolean allowed() {
    var place = MC.level.dimensionType();
    return (
      Config.SHADERS.get() &&
      Shaders.ready() &&
      Looks.ready() &&
      place.effectsLocation().equals(BuiltinDimensionTypes.OVERWORLD_EFFECTS) &&
      place.ambientLight() == 0 &&
      !Others.packInUse()
    );
  }

  /** Once a frame, because the sun and the moon also move between ticks */
  static void aim(float partial) {
    float angle = MC.level.getSunAngle(partial);
    circle(SUN, angle, 35);
    circle(MOON, angle + Mth.PI, 55);
    float dark = at(DARK, dead);

    NOW.clear();
    NOW.putAll(Looks.mix(sunny, moony, night));
    disc("Sun", SUN, sunny, 1 - night, 1);
    disc("Moon", MOON, moony, night, at(GROWN, dead));
    put("Night", night);
    put("HandLight", 1, 1, 1);
    put("Five", Math.max(5 - dead, 0));
    put("Hand", HAND.x, HAND.y, HAND.z);
    boolean stuck = dead > STUCK;
    put("Phase", stuck ? 0 : MC.level.getMoonPhase());
    float full = stuck ? 1 : MC.level.getMoonBrightness();
    float moonlight = Mth.lerp(full, 0.45F, 1);

    // Things get lit by one of them, and it fades out before the other one takes over
    boolean day = SUN.y > -0.03F;
    float shine = day
      ? smooth(-0.01F, 0.07F, SUN.y)
      : smooth(0.03F, 0.14F, MOON.y) * moonlight * at(MOONLIT, dead);
    put("Light", day ? SUN : MOON);
    // The Wither makes everything darker, even torches. Afterwards the game goes a bit below 0
    float gloom = Math.max(MC.gameRenderer.getDarkenWorldAmount(partial), 0);
    float wither = 1 - 0.6F * gloom;
    shine *= wither * (1 - 0.85F * rain);
    put("LightColor", day ? sunny : moony, shine);
    // Clouds are so high up that the sun still reaches them after it's gone down here
    boolean late = SUN.y > -0.1F;
    float above = late
      ? smooth(-0.1F, -0.01F, SUN.y)
      : smooth(0.06F, 0.15F, MOON.y) *
        moonlight *
        Mth.lerp(dark, 1.15F, 0.6F);
    put("CloudDir", late ? SUN : MOON);
    above *= wither * (1 - 0.7F * rain);
    put("CloudLight", late ? sunny : moony, above);
    weather(wither);
    put("Wither", wither);
    put("TorchLight", NOW, wither);
    put("CaveLight", NOW, wither);
    float cover = NOW.get("Cover")[0];
    float more = cover * night * at(CLOSED, dead);
    put("Closed", Math.min(more, Math.max(0.8F - cover, 0)));
    put("Rain", drops);
    put("Wet", wet);
    put("Dye", Waters.here());
    float mist = fog();
    put("Fog", mist);
    float dense = Mth.lerp(mist, NOW.get("Density")[0], THICK);
    put("Density", (dense * Config.FOG.get()) / 100F);
    // Thick fog is all you see, so it has to get darker with every death too
    float dim = 1 - 0.6F * mist * night * dark;
    put("FogNear", NOW, wither);
    put("FogFar", NOW, dim * wither);
    put("FogLight", NOW, dim);
    Gloom.shade(night, at(SKYLIT, dead));
    Gloom.close(partial);
    Omens.aim(partial);
  }

  /** Their paths lean over, so they never stand right above you and shadows stay long */
  private static void circle(Vector3f at, float angle, float lean) {
    at.set(0, 1, 0).rotateZ(angle).rotateX(lean * Mth.DEG_TO_RAD);
  }

  private static void disc(
    String name,
    Vector3f at,
    Map<String, float[]> look,
    float here,
    float size
  ) {
    float clear = 1 - rain;
    put(name, at);
    put(name + "Glow", look, "Glow", here * (1 - 0.7F * rain));
    put(name + "Orb", look, "Orb", Mth.lerp(here, 0.3F, 1) * clear);
    put(name + "Size", look, "OrbSize", size);
    put(name + "Hazy", look, "Hazy", Mth.lerp(here, 0.2F, 1) * clear);
    put(name + "Ring", look, "Ring", here * clear);
  }

  private static void weather(float wither) {
    if (rain <= 0 && wither == 1) return;
    float cover = NOW.get("Cover")[0];
    put("Cover", Mth.lerp(rain, cover, Math.max(cover, 0.82F)));
    put("Stars", NOW.get("Stars")[0] * (1 - rain));
    put("Milky", NOW.get("Milky")[0] * (1 - rain));
    put("Five", NOW.get("Five")[0] * (1 - rain));
    float dim = (1 - 0.35F * rain - 0.3F * storm) * wither;
    for (String name : new String[] {
      "Zenith",
      "Horizon",
      "Away",
      "CloudTop",
      "CloudLow",
      "SkyLight",
    }) {
      float[] color = NOW.get(name);
      float grey = color[0] * 0.3F + color[1] * 0.59F + color[2] * 0.11F;
      float[] wet = new float[3];
      for (int i = 0; i < 3; i++) {
        wet[i] = Mth.lerp(rain * 0.8F, color[i], grey) * dim;
      }
      NOW.put(name, wet);
    }
  }

  static void fill(ShaderInstance shader) {
    NOW.forEach((name, value) -> shader.safeGetUniform(name).set(value));
  }

  static float[] get(String name) {
    return NOW.get(name);
  }

  static void put(String name, float... value) {
    NOW.put(name, value);
  }

  private static void put(String name, Vector3f value) {
    put(name, value.x, value.y, value.z);
  }

  private static void put(String name, Map<String, float[]> look, float times) {
    put(name, look, name, times);
  }

  private static void put(
    String name,
    Map<String, float[]> look,
    String from,
    float times
  ) {
    float[] value = look.get(from).clone();
    for (int i = 0; i < value.length; i++) value[i] *= times;
    NOW.put(name, value);
  }

  /** In between two deaths it's a bit of both */
  private static float at(float[] steps, float dead) {
    int i = Mth.clamp((int) dead, 0, steps.length - 2);
    return Mth.lerp(dead - i, steps[i], steps[i + 1]);
  }

  static float smooth(float from, float to, float value) {
    float part = Mth.clamp((value - from) / (to - from), 0, 1);
    return (float) Mth.smoothstep(part);
  }
}
