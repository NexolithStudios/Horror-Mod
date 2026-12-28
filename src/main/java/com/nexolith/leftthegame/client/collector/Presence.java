package com.nexolith.leftthegame.client.collector;

import com.nexolith.leftthegame.entity.CollectorEntity;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** What gives him away: a red glow in the fog, and flames that lean the other way */
public final class Presence {

  private static final Minecraft MC = Minecraft.getInstance();
  private static CollectorEntity him;
  private static float glow;
  private static Vec3 head = Vec3.ZERO;
  private static Vec3 lean = Vec3.ZERO;

  public static void onTick(ClientTickEvent.Post event) {
    him = null;
    if (MC.level == null || MC.player == null) return;
    for (var entity : MC.level.entitiesForRendering()) {
      if (entity instanceof CollectorEntity collector) him = collector;
    }
    Vec3 to = Vec3.ZERO;
    boolean still = false;
    if (him != null) {
      Vec3 away = MC.player
        .position()
        .subtract(him.position())
        .multiply(1, 0, 1);
      to = away.normalize().scale(Mth.clamp((60 - away.length()) / 40, 0, 1));
      still =
        him.isVisuallyCrawling() ||
        him.position().distanceTo(new Vec3(him.xo, him.yo, him.zo)) < 0.05;
    }
    lean = lean.lerp(to, 0.07);
    // It goes out when he shows up somewhere else, but not when he runs
    glow = Mth.approach(glow, still ? 1 : 0, still ? 0.02F : 0.1F);
  }

  /** Points away from him, longer the closer he is */
  public static Vec3 lean() {
    return lean;
  }

  /** For the fog. A negative brightness makes it red */
  public static List<Vector4f> glow(Vec3 camera) {
    if (glow == 0) return List.of();
    // When he's gone it fades where he was
    if (him != null) head = him.head;
    Vector3f at = head.subtract(camera).toVector3f();
    return List.of(new Vector4f(at, glow * -0.5F));
  }
}
