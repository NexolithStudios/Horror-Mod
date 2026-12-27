package com.nexolith.leftthegame.fake;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.memory.WorldMemory;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/**
 * Who comes and goes when. You're alone at first, someone joins on the first
 * evening and the others over the next days.
 */
public final class Schedule {

  private static final int MINUTE = 20 * 60;
  private static final int DAY = 24000;

  /** More at once would feel crowded */
  private static final int MOST = 3;
  /** Only one of them plays while a tick takes longer, in nanoseconds */
  private static final long SLOW = 35_000_000;
  /** And nobody joins during this, like right after the world was opened */
  private static final long STUCK = 150_000_000;
  /** Days after the first one until the others know about this world */
  private static final float[] DAYS = { 0, 1.1F, 2.4F, 4, 5.7F };

  /** Nobody comes or goes on their own, for testing */
  public static boolean paused;

  static void tick(MinecraftServer server) {
    if (paused || server.getTickCount() % 20 != 0) return;
    WorldMemory memory = WorldMemory.get(server);
    boolean real = someoneReal(server);
    if (real) {
      if (memory.played == 0) memory.began = server.overworld().getDayTime();
      memory.played += 20;
      memory.quiet -= 20;
      memory.strangers -= 20;
      memory.setDirty();
    }
    int online = FakePeople.online(server).size();
    boolean room =
      real &&
      online < MOST &&
      memory.quiet <= 0 &&
      server.getAverageTickTimeNanos() < (online == 0 ? STUCK : SLOW);
    for (FakePerson person : List.copyOf(memory.people)) {
      // Without anyone real they only stay until their time is up
      if (person.dead || (!real && !person.online)) continue;
      // Someone comes back sooner if there's nobody else
      person.left -= online == 0 ? 60 : 20;
      if (person.left > 0) continue;
      if (person.online) {
        goodbye(server, person);
      } else if (room && FakePeople.join(server, person)) {
        return;
      }
    }
    if (room && memory.strangers <= 0 && someoneNew(server, memory)) {
      FakePeople.join(server, FakePeople.newPerson(server));
    }
  }

  public static boolean someoneReal(MinecraftServer server) {
    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
      if (!(player instanceof Body)) return true;
    }
    return false;
  }

  private static boolean someoneNew(
    MinecraftServer server,
    WorldMemory memory
  ) {
    int known = memory.people.size();
    long time = server.overworld().getDayTime();
    // Commands can turn the clock back or stop it, this one only goes on
    int played = memory.played - memory.firstPlayed;
    if (known == 0) {
      if (played < 9 * MINUTE) return false;
      // Right when it gets dark, or later if you slept through that
      boolean later = time / DAY > memory.began / DAY || played > DAY;
      return later || time % DAY > 12400;
    }
    if (known >= FakePeople.REGULARS) return false;
    return Math.max(time - memory.firstJoin, played) > DAYS[known] * DAY;
  }

  /** How long they stay, in ticks */
  static int stay(RandomSource random) {
    return random.nextInt(25, 55) * MINUTE;
  }

  static int away(RandomSource random) {
    return random.nextInt(10, 40) * MINUTE;
  }

  /** Someone just left, the next one doesn't come right away */
  static int quiet(RandomSource random) {
    return random.nextInt(2, 8) * MINUTE;
  }

  /** And it takes a while until someone new hears about this world */
  static int strangers(RandomSource random) {
    return random.nextInt(10, 30) * MINUTE;
  }

  /** Writes something first, and finishes the fight if it doesn't take long */
  private static void goodbye(MinecraftServer server, FakePerson person) {
    Body body = person.body;
    boolean late = person.left < -3 * MINUTE;
    if (body == null || (!late && !body.mind.calm())) return;
    if (!person.leaving) {
      person.leaving = true;
      body.mind.talk.say("leave");
    } else if (late || !body.mind.talk.busy()) {
      FakePeople.leave(server, person);
    }
  }
}
