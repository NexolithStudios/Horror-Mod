package com.nexolith.horror.director;

import com.nexolith.horror.HorrorConfig;
import com.nexolith.horror.event.HorrorEvent;
import net.minecraft.Util;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Decides when something heppens to a player. */
public final class HorrorDirector {

  public static void onPlayerTick(PlayerTickEvent.Post event) {
    if (!(event.getEntity() instanceof ServerPlayer player)) return;
    if (player.tickCount % 20 != 0) return; // once a second
    if (!player.gameMode.isSurvival() || !player.isAlive()) return;

    double frequency = HorrorConfig.EVENT_FREQUENTCY.get();
    if (frequency == 0) return;

    PlayerHorrorData data = PlayerHorrorData.get(player);
    data.addDread(isInDark(player) ? 0.1F : 0.05F);
    if (--data.cooldown > 0) return;

    data.cooldown = 10; // if nothing fits, try again soon
    var events = Util.shuffledCopy(HorrorEvent.values(), player.getRandom());
    for (HorrorEvent next : events) {
      if (data.dread >= next.minDread && next.run(player)) {
        float wait = Mth.lerp(data.dread / 100, 600, 180);
        wait *= Mth.randomBetween(player.getRandom(), 0.6F, 1.4F);
        data.cooldown = (int) (wait / frequency);
        return;
      }
    }
  }

  private static boolean isInDark(ServerPlayer player) {
    return player.level().getMaxLocalRawBrightness(player.blockPosition()) < 8;
  }
}
