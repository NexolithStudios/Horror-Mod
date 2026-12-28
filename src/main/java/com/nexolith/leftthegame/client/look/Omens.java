package com.nexolith.leftthegame.client.look;

import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.Omen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Things at the end of the world. Everyone sees their own, so nobody can prove it */
final class Omens {

  private static final ResourceLocation PICTURE = LeftTheGame.id(
    "textures/environment/giant.png"
  );
  /** How big he looks, as a slope from you to the top of his head */
  private static final float TALL = 0.5F;
  /** In degrees. Closer than the first one you've seen him, past the second one you can't */
  private static final int SEEN = 30,
    AWAY = 82;
  /** Ticks between two pulses of the same lightning, so it's never more than three in a second */
  private static final int PAUSE = 7;

  private static final Minecraft MC = Minecraft.getInstance();
  private static final RandomSource DICE = RandomSource.create();

  /** Which way he stands and which way the lightning is, both as angles */
  private static float giant, storm;
  /** He's hiding the stars, or he's standing in the lightning */
  private static boolean there, lit;
  private static int untilHole = 3000,
    untilStorm = 1500;
  /** Ticks you've looked at him, and how long he waits if you never do */
  private static int seen, patience;
  /** What's left of this storm, and of this one lightning */
  private static int strikes, pulses, untilPulse;
  private static float bright, before;
  /** Real lightning, the kind you can hear. It lights up everything */
  private static float bolt, boltBefore;
  private static int sinceBolt;

  /** Only counts the time when it could happen, so days and rain don't use it up */
  static void tick(boolean clear, float dead) {
    // In the menu everything stands still, so a flash would never end
    if (MC.isPaused()) return;
    before = bright;
    bright *= 0.66F;
    boltBefore = bolt;
    bolt *= 0.66F;
    if (sinceBolt++ >= PAUSE && MC.level.getSkyFlashTime() > 0) {
      bolt = 1;
      sinceBolt = 0;
    }
    if (Omen.asked != null && clear) {
      ask(Omen.asked);
      Omen.asked = null;
    }
    hole(clear, dead);
    lightning(clear, dead);
  }

  private static void ask(Omen.Kind kind) {
    if (kind == Omen.Kind.HOLE) {
      untilHole = 0;
      return;
    }
    there = false;
    lit = kind == Omen.Kind.HIM && stand(0, 40);
    storm = lit ? giant : look() + (DICE.nextFloat() - 0.5F);
    pulses = 3;
  }

  /** Something huge stands in front of the stars. Once you've seen it and look away, it's gone */
  private static void hole(boolean clear, float dead) {
    if (!there) {
      if (!clear || lit || untilHole-- > 0) return;
      there = stand(AWAY, 180);
      untilHole = 100;
      seen = 0;
      patience = 5000;
      return;
    }
    float off = off(giant);
    if (off < SEEN) seen++;
    boolean done = seen > 12 || patience-- < 0 || !clear;
    if (!done || off < AWAY) return;
    there = false;
    untilHole = (int) (wait(5000, 25000) / (1 + dead * 0.3F));
  }

  private static void lightning(boolean clear, float dead) {
    if (MC.options.hideLightningFlash().get()) {
      pulses = 0;
      lit = false;
      return;
    }
    if (pulses > 0) {
      if (untilPulse-- > 0) return;
      // If he's standing there, you should get to see him
      bright = lit ? 1 : 0.45F + 0.55F * DICE.nextFloat();
      untilPulse = PAUSE + DICE.nextInt(4);
      pulses--;
      return;
    }
    if (bright < 0.01F) lit = false;
    if (!clear || untilStorm-- > 0) return;
    if (strikes == 0) {
      strikes = 4 + DICE.nextInt(8);
      storm = DICE.nextFloat() * Mth.TWO_PI;
    }
    strikes--;
    storm += (DICE.nextFloat() - 0.5F) * 0.5F;
    // Only where you can see it, or he'd stand there for nothing
    if (dead > 1.5F && !there && DICE.nextInt(14) == 0 && stand(0, 40)) {
      lit = true;
      storm = giant;
    }
    pulses = 1 + DICE.nextInt(3);
    int next = strikes > 0 ? wait(90, 420) : wait(3000, 11000);
    untilStorm = (int) (next / (1 + dead * 0.15F));
  }

  private static int wait(int least, int most) {
    return least + DICE.nextInt(most - least);
  }

  /** Finds him a place that far from where you look, where no hill or wall is in the way */
  private static boolean stand(float from, float to) {
    for (int i = 0; i < 24; i++) {
      float angle = DICE.nextFloat() * Mth.TWO_PI;
      float off = off(angle);
      if (off < from || off > to || !open(angle)) continue;
      giant = angle;
      return true;
    }
    return false;
  }

  private static boolean open(float angle) {
    Vec3 eye = MC.player.getEyePosition();
    var way = new ClipContext(
      eye,
      eye.add(chest(angle).scale(120)),
      ClipContext.Block.VISUAL,
      ClipContext.Fluid.NONE,
      MC.player
    );
    return MC.level.clip(way).getType() == HitResult.Type.MISS;
  }

  private static Vec3 chest(float angle) {
    return new Vec3(Mth.cos(angle), TALL * 0.4, Mth.sin(angle)).normalize();
  }

  /** How many degrees you'd have to turn to look right at him */
  private static float off(float angle) {
    Vec3 look = new Vec3(MC.gameRenderer.getMainCamera().getLookVector());
    double near = Mth.clamp(look.dot(chest(angle)), -1, 1);
    return (float) Math.toDegrees(Math.acos(near));
  }

  private static float look() {
    return (MC.gameRenderer.getMainCamera().getYRot() + 90) * Mth.DEG_TO_RAD;
  }

  static float bolt() {
    return bolt;
  }

  static void aim(float partial) {
    float flash = Mth.lerp(partial, before, bright);
    float pose = lit ? 1 : 0;
    Mood.put("Giant", Mth.cos(giant), Mth.sin(giant), TALL, pose);
    Mood.put("Hidden", there ? Mood.get("Night")[0] : 0, pose);
    Mood.put("Flash", Mth.cos(storm), Mth.sin(storm), flash);
    Mood.put("Bolt", Mth.lerp(partial, boltBefore, bolt));
    // The land sees a little of it too
    float[] light = Mood.get("SkyLight").clone();
    for (int i = 0; i < 3; i++) light[i] += flash * (0.05F + 0.02F * i);
    Mood.put("SkyLight", light);
  }

  static void fill(ShaderInstance shader) {
    var picture = MC.getTextureManager().getTexture(PICTURE);
    shader.setSampler("GiantSampler", picture);
  }
}
