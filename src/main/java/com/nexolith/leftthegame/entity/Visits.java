package com.nexolith.leftthegame.entity;

import com.nexolith.leftthegame.Look;
import com.nexolith.leftthegame.fake.FakePeople;
import com.nexolith.leftthegame.memory.WorldMemory;
import it.unimi.dsi.fastutil.HashCommon;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Which nights he comes, who for, and the fog that comes with him */
public final class Visits {

  /** The first two nights are quiet */
  private static final int FIRST_NIGHT = 2;

  private long planned = -1;
  private UUID prey;
  /** Visits left tonight, and ticks until something happens */
  private int left, wait;
  private boolean fog, forced;
  private CollectorEntity him;

  public static void onTick(ServerTickEvent.Post event) {
    MinecraftServer server = event.getServer();
    WorldMemory.get(server).visits.tick(server);
  }

  /** You can't sleep before he's been, unless you hide in a cave */
  public static void onSleep(CanPlayerSleepEvent event) {
    ServerPlayer player = event.getEntity();
    Visits visits = WorldMemory.get(player.server).visits;
    if (event.getProblem() != null || visits.left == 0) return;
    if (!player.getUUID().equals(visits.prey) || !outside(player)) return;
    event.setProblem(Player.BedSleepingProblem.NOT_SAFE);
  }

  /** Right now, whatever the time is */
  public void start(ServerPlayer player) {
    if (him != null) him.discard();
    him = null;
    // Whoever he was after gets their normal look back
    fog = false;
    ServerPlayer last = player.server.getPlayerList().getPlayer(prey);
    if (last != null) send(last);
    prey = player.getUUID();
    left = 1;
    wait = 0;
    forced = true;
  }

  private void tick(MinecraftServer server) {
    ServerLevel level = server.overworld();
    long day = level.getDayTime() / 24000;
    long time = level.getDayTime() % 24000;
    boolean night = time > 12000 && time < 23000;
    if (!forced && !fog) {
      if (night && day != planned) plan(server, day);
      if (!night) left = 0;
    }
    if (left == 0) return;
    ServerPlayer player = server.getPlayerList().getPlayer(prey);
    boolean ready = player != null && outside(player) && (night || forced);
    boolean before = fog;
    wait--;
    if (!fog) {
      if (wait > 0 || !ready) return;
      // The fog rolls in first
      fog = true;
      wait = 260;
    } else if (!ready || (him != null && him.isRemoved()) || wait < -600) {
      if (him != null) him.leave();
      // If there was nowhere to stand, the fog was all you get
      if (him != null || ready) left--;
      him = null;
      fog = forced = false;
      wait = level.random.nextInt(1200, 2400);
    } else if (him == null && wait < 0 && wait % 10 == 0) {
      double distance = 40 - 4 * Look.of(server).dead();
      Spots.find(player, distance).ifPresent(spot -> {
        him = ModEntities.COLLECTOR.get().create(level);
        him.follow(player, spot);
        level.addFreshEntity(him);
        wait = 1600;
      });
    }
    // Again every second, because everyone gets a new look when someone dies
    boolean again = fog && server.getTickCount() % 20 == 0;
    if (player != null && (fog != before || again)) send(player);
  }

  /** Thick fog for the one he's after. Nobody else gets it */
  private void send(ServerPlayer player) {
    Look look = Look.of(player.server);
    float thick = fog ? Math.max(look.fog(), 0.75F) : look.fog();
    PacketDistributor.sendToPlayer(
      player,
      new Look(look.dead(), look.night(), thick)
    );
  }

  private void plan(MinecraftServer server, long day) {
    var players = server
      .getPlayerList()
      .getPlayers()
      .stream()
      .filter(FakePeople::real)
      .toList();
    if (players.isEmpty()) return;
    planned = day;
    int dead = Look.of(server).dead();
    // The same night always turns out the same, even after a restart
    long seed = HashCommon.mix(server.overworld().getSeed() + day);
    var random = RandomSource.create(seed);
    float chance = day < FIRST_NIGHT ? 0 : 0.4F + 0.1F * dead;
    if (day == FIRST_NIGHT) chance = 1;
    if (random.nextFloat() >= chance) return;
    prey = Util.getRandom(players, random).getUUID();
    left = 1 + dead / 2;
    wait = random.nextInt(1200, 4800);
  }

  /** Under the open sky or in a house, but not down in a cave */
  private static boolean outside(ServerPlayer player) {
    if (!player.isAlive() || player.isSpectator()) return false;
    if (player.level().dimension() != Level.OVERWORLD) return false;
    int top = player
      .level()
      .getHeight(
        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
        player.getBlockX(),
        player.getBlockZ()
      );
    return top - player.getY() < 8;
  }
}
