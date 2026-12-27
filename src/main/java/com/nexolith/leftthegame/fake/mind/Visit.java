package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Legs;
import com.nexolith.leftthegame.fake.way.Legs.Pace;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Runs over to somebody, says hi the way people do and looks on for a bit */
final class Visit implements Job {

  private final ServerPlayer friend;
  private int stage;
  private int again;

  Visit(ServerPlayer friend) {
    this.friend = friend;
  }

  @Override
  public Act next(Body me, boolean worked) {
    if (!worked || !friend.isAlive() || friend.isSpectator()) return null;
    // Something came up on the way
    if (stage == 1 && !friend.closerThan(me, 8)) {
      if (++again > 3) return null;
      stage = 0;
    }
    var notes = me.person.notes;
    if (stage == 1 && notes.home == null) notes.home = me.blockPosition();
    if (stage == 2) me.person.greeted = true;
    var random = me.getRandom();
    return switch (stage++) {
      case 0 -> new Follow();
      case 1 -> Do.lookAt(friend, 8 + random.nextInt(20));
      case 2 -> Do.greet(friend);
      case 3 -> Do.lookAt(friend, 30 + random.nextInt(80));
      default -> null;
    };
  }

  /** Close enough to talk, wherever they go in the meantime */
  private final class Follow implements Act {

    private Goal goal;
    private BlockPos at = BlockPos.ZERO;
    private int ticks;
    private int most;
    private int lost;

    @Override
    public Result tick(Body me) {
      if (friend.level() != me.level()) return Result.FAILED;
      double far = me.distanceTo(friend);
      if (most == 0) most = 600 + (int) (far * 8);
      if (++ticks > most) return Result.FAILED;
      if (far < 4 && me.hasLineOfSight(friend)) {
        me.legs.stop();
        return Result.DONE;
      }
      BlockPos spot = friend.blockPosition();
      // The further away they are, the less a few steps matter
      boolean moved = !at.closerThan(spot, 2.5 + far / 6);
      if (goal == null || (ticks % 40 == 0 && moved)) {
        goal = Goal.near(spot, 2.5F);
        at = spot;
      }
      Legs.State state = me.legs.go(goal, Pace.NORMAL, false);
      if (me.legs.going()) return Result.GOING;
      goal = null;
      me.legs.stop();
      boolean close = state == Legs.State.THERE;
      return !close && ++lost > 2 ? Result.FAILED : Result.GOING;
    }
  }
}
