package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.body.Mouse;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Legs.Pace;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;

/** Walks over something on the ground until it's theirs */
final class Fetch implements Act {

  private final ItemEntity item;
  private BlockPos at;
  private int ticks;
  private int there;

  Fetch(ItemEntity item) {
    this.item = item;
    at = item.blockPosition();
  }

  @Override
  public Result tick(Body me) {
    if (item.isRemoved()) {
      me.legs.stop();
      return Result.DONE;
    }
    // It may have been rolling or falling
    if (ticks % 20 == 19) at = item.blockPosition();
    if (++ticks > 300) return giveUp(me);
    me.legs.go(Goal.near(at, 0.9F), Pace.NORMAL, false);
    return switch (me.legs.state()) {
      case LOST -> giveUp(me);
      case THERE -> {
        if (++there > 25) yield giveUp(me);
        // Half a step closer still
        if (there > 2 && me.distanceToSqr(item) > 0.3) {
          float yaw = Mouse.yawOf(item.position().subtract(me.position()));
          if (Steps.safe(me, yaw)) me.keys.walk(yaw - me.getYRot());
        }
        yield Result.GOING;
      }
      default -> Result.GOING;
    };
  }

  private Result giveUp(Body me) {
    me.eyes().giveUp(item.blockPosition());
    me.legs.stop();
    // Not worth making a fuss about
    return Result.DONE;
  }
}
