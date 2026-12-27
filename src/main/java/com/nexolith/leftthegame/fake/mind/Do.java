package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.body.Hands;
import com.nexolith.leftthegame.fake.mind.Act.Result;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Legs;
import com.nexolith.leftthegame.fake.way.Legs.Pace;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** All the small things someone can do */
final class Do {

  static Act walk(Goal goal) {
    return walk(goal, Pace.NORMAL, false);
  }

  /** Goes through dirt and stone if that's quicker */
  static Act digTo(Goal goal) {
    return walk(goal, Pace.NORMAL, true);
  }

  static Act walk(Goal goal, Pace pace, boolean dig) {
    return me -> {
      var state = me.legs.go(goal, pace, dig);
      if (me.legs.going()) return Result.GOING;
      me.legs.stop();
      return switch (state) {
        case THERE -> Result.DONE;
        default -> Result.FAILED;
      };
    };
  }

  /** Away from what was just after them, or null if that's far enough */
  @Nullable
  static Act leave(Body me) {
    BlockPos danger = me.legs.danger();
    if (danger == null) return null;
    if (!danger.closerToCenterThan(me.position(), 16)) return null;
    Act walk = within(400, walk(Goal.away(danger, 22, me.terrain)));
    // Without a way out they just stay
    return it ->
      walk.tick(it) == Result.GOING ? Result.GOING : Result.DONE;
  }

  /** Only worth it if it doesn't take too long */
  static Act within(int ticks, Act act) {
    return new Act() {
      private int left = ticks;

      @Override
      public Result tick(Body me) {
        if (--left > 0) return act.tick(me);
        me.legs.stop();
        return Result.FAILED;
      }
    };
  }

  /** Up for air, and only down again once there's enough of it */
  static Act breathe() {
    return me -> {
      if (me.isEyeInFluid(FluidTags.WATER)) {
        Goal up = Goal.air(me.terrain);
        var state = me.legs.go(up, Pace.RUN, true);
        if (state == Legs.State.THERE) {
          // Shafts are narrow, half under an edge nobody gets up there
          if (up.reached(me.blockPosition())) me.legs.center();
          else me.legs.stop();
        }
        return state == Legs.State.LOST ? Result.FAILED : Result.GOING;
      }
      me.legs.stop();
      // Or a river takes them over the next waterfall
      if (me.legs.drifts()) me.legs.center();
      // Whatever waits for them up here matters more
      boolean enough =
        me.getAirSupply() > me.getMaxAirSupply() - 30 ||
        me.eyes().danger() != null;
      return enough ? Result.DONE : Result.GOING;
    };
  }

  /** Close enough to a block to use it, and with nothing in between */
  static Act reach(BlockPos pos, boolean dig) {
    return new Act() {
      @Nullable
      private Goal goal;

      private float close = 3;

      @Override
      public Result tick(Body me) {
        if (goal == null) goal = Goal.reach(pos, me.terrain);
        var state = me.legs.go(goal, Pace.NORMAL, dig);
        if (me.legs.going()) return Result.GOING;
        me.legs.stop();
        if (me.hands.reaches(pos)) return Result.DONE;
        if (state == Legs.State.LOST || --close < 1) return Result.FAILED;
        goal = Goal.near(pos, close);
        return Result.GOING;
      }
    };
  }

  static Act dig(BlockPos pos) {
    return new Act() {
      private int ticks;

      @Override
      public Result tick(Body me) {
        // A cobweb takes 20 seconds without a sword, nobody digs any longer
        return ++ticks > 450 ? Result.FAILED : of(me.hands.dig(pos));
      }
    };
  }

  static Act place(BlockPos pos, Predicate<ItemStack> what) {
    return new Act() {
      private int ticks;

      @Override
      public Result tick(Body me) {
        return ++ticks > 60 ? Result.FAILED : of(me.hands.place(pos, what));
      }
    };
  }

  private static Result of(Hands.Work work) {
    return switch (work) {
      case BUSY -> Result.GOING;
      case DONE -> Result.DONE;
      case STUCK -> Result.FAILED;
    };
  }

  static Act use(BlockPos pos) {
    return new Act() {
      private int ticks;

      @Override
      public Result tick(Body me) {
        if (me.hands.use(pos)) return Result.DONE;
        return ++ticks > 100 ? Result.FAILED : Result.GOING;
      }
    };
  }

  /** Stands around, and mostly looks at nothing special */
  static Act pause(int ticks) {
    return new Act() {
      private int left = ticks;

      @Override
      public Result tick(Body me) {
        var random = me.getRandom();
        if (random.nextInt(35) == 0) {
          float yaw = me.getYRot() + 70 * (float) random.nextGaussian();
          me.mouse.turn(yaw, 12 * (float) random.nextGaussian(), 6);
        }
        return --left <= 0 ? Result.DONE : Result.GOING;
      }
    };
  }

  static Act lookAt(Entity target, int ticks) {
    return new Act() {
      private int left = ticks;

      @Override
      public Result tick(Body me) {
        me.mouse.at(target, 4);
        return --left <= 0 ? Result.DONE : Result.GOING;
      }
    };
  }

  /** Something happened over there */
  static Act lookAt(Vec3 spot, int ticks) {
    return new Act() {
      private int left = ticks;

      @Override
      public Result tick(Body me) {
        me.mouse.at(spot, 6);
        return --left <= 0 ? Result.DONE : Result.GOING;
      }
    };
  }

  /** The way everyone says hi in this game */
  static Act greet(Entity target) {
    return new Act() {
      private int tick;

      @Override
      public Result tick(Body me) {
        me.mouse.at(target, 4);
        int beat = 3 + Mth.floor(3 * me.habits.turning());
        tick++;
        me.keys.sneak = tick > 10 && ((tick - 10) / beat) % 2 == 0;
        return tick > 10 + 6 * beat ? Result.DONE : Result.GOING;
      }
    };
  }

  /** Throws junk far behind them, or they'd pick it up again right away */
  static Act toss() {
    return new Act() {
      private float yaw = Float.NaN;
      private int wait;

      @Override
      public Result tick(Body me) {
        var random = me.getRandom();
        if (Float.isNaN(yaw)) {
          yaw = me.getYRot() + 150 + 60 * random.nextFloat();
        }
        me.mouse.turn(yaw, -25, 12);
        if (!me.mouse.settled() || --wait > 0) return Result.GOING;
        if (!me.bag.toss()) return Result.FAILED;
        wait = 5 + random.nextInt(6);
        boolean done = me.bag.free() > 5 || me.bag.junk() < 0;
        return done ? Result.DONE : Result.GOING;
      }
    };
  }

  /** Something happens the moment it's their turn */
  static Act now(Predicate<Body> what) {
    return me -> what.test(me) ? Result.DONE : Result.FAILED;
  }

  /** Eats or drinks whatever fits until it's gone */
  static Act eat(Predicate<ItemStack> what) {
    return new Act() {
      private int before = -1;
      private int ticks;

      @Override
      public Result tick(Body me) {
        int count = me.bag.count(what);
        if (before < 0) before = count;
        if (count < before) return Result.DONE;
        if (count == 0 || ++ticks > 100) return Result.FAILED;
        if (me.bag.hold(what)) me.hands.useItem();
        return Result.GOING;
      }
    };
  }
}
