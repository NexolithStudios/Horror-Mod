package com.nexolith.leftthegame.client.held;

import com.nexolith.leftthegame.client.collector.Presence;
import com.nexolith.leftthegame.client.look.Frame;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** A lantern on its chain: it lags behind the hand, then swings until it settles */
public final class Swing {

  private static final Minecraft MC = Minecraft.getInstance();
  private static final Map<Integer, Swing> ALL = new HashMap<>();

  private Vec3 hand;
  private Vec3 move = Vec3.ZERO;
  private Vec3 speed = Vec3.ZERO;
  private Vec3 tilt = Vec3.ZERO;
  private Vec3 last = Vec3.ZERO;

  public static void onTick(ClientTickEvent.Post event) {
    if (MC.level == null || MC.isPaused()) return;
    ALL.keySet().removeIf(id -> MC.level.getEntity(id) == null);
    for (Player player : MC.level.players()) {
      ALL.computeIfAbsent(player.getId(), id -> new Swing()).tick(player);
    }
  }

  /** Which way it hangs right now */
  static Vec3 down(LivingEntity holder) {
    Swing swing = ALL.get(holder.getId());
    Vec3 down = new Vec3(0, -1, 0).add(Presence.lean().scale(0.3));
    return swing == null
      ? down
      : down.add(swing.last.lerp(swing.tilt, Frame.partial(holder)));
  }

  /** Which way a flame points: up, but blown back when you run */
  static Vec3 up(LivingEntity holder) {
    Swing swing = ALL.get(holder.getId());
    Vec3 up = new Vec3(0, 1, 0).add(Presence.lean());
    return swing == null ? up : up.subtract(swing.move.scale(1.5));
  }

  private void tick(Player player) {
    float step = Mth.sin(player.walkDist * Mth.PI) * player.bob * 0.6F;
    Vec3 now = player
      .position()
      .add(
        new Vec3(step - 0.5, 0, 0.9)
          .xRot(-player.getXRot() * Mth.DEG_TO_RAD)
          .yRot(-player.getYRot() * Mth.DEG_TO_RAD)
      );
    if (hand == null || hand.distanceTo(now) > 4) hand = now;
    Vec3 moved = now.subtract(hand);
    Vec3 pull = moved.subtract(move).scale(1.4).add(tilt.scale(0.16));
    speed = speed.subtract(pull).scale(0.93).multiply(1, 0, 1);
    last = tilt;
    tilt = tilt.add(speed);
    if (tilt.length() > 0.9) tilt = tilt.normalize().scale(0.9);
    move = moved;
    hand = now;
  }
}
