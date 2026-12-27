package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Legs;
import com.nexolith.leftthegame.fake.way.Legs.Pace;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.item.Items;

/** Just away from here, or out of sight if that one throws things */
final class Flee implements Act {

  private LivingEntity from;
  private final float distance;
  /** Everyone they had in mind when they chose this way */
  private final Set<Mob> known = new HashSet<>();
  private Goal goal;
  private Fight fight;
  private int ticks;
  private int stands;
  /** 1 once there's nothing to hide behind, 2 if there's no land either */
  private int worse;

  Flee(LivingEntity from, float distance) {
    this.from = from;
    this.distance = distance;
  }

  @Override
  public Result tick(Body me) {
    me.legs.avoid(from.isAlive() ? from.blockPosition() : null);
    if (fight != null) return fight.tick(me);
    // It would be for nothing if they stop digging now
    boolean digs = me.hands.digs();
    if (!from.isAlive() || safe(me)) return Result.DONE;
    if (++ticks > 300 && !digs) return Result.DONE;
    boolean news = news(me);
    double far = me.distanceTo(from);
    boolean wet = from.isInWater();
    boolean slow = wet && (me.afloat() || (armed() && worse == 0));
    boolean again = ticks % (slow ? 100 : 30) == 0 && !digs;
    // They fell in, and no way on land starts down there
    boolean fell =
      wet && me.afloat() && worse < 2 && !(goal instanceof Goal.Ashore);
    if (goal == null || news || again || fell) goal = where(me);
    // Some banks are too high, and some land has nothing to hide behind
    boolean dig = goal instanceof Goal.Hidden || goal instanceof Goal.Ashore;
    Legs.State state = me.legs.go(goal, Pace.RUN, dig);
    if (state == Legs.State.LOST && worse < 2 && armed()) {
      if (wet && !me.afloat()) {
        // Nobody waits for the next one to hit them
        worse++;
        goal = null;
        return Result.GOING;
      }
    }
    stands = me.legs.moving() ? 0 : stands + 1;
    // No way out, so it's that thing or them
    if (from instanceof Enemy && stands > (far < 4 ? 15 : 40)) {
      if (far < 4 || (shoots() && !from.isInWater())) {
        fight = new Fight(from);
        return Result.GOING;
      }
    }
    // They stay in their corner for a while and wait for it
    boolean waits = from instanceof Enemy && !from.isInWater();
    boolean lost = state == Legs.State.LOST && !waits;
    if (lost || stands > 100) return Result.FAILED;
    if (state == Legs.State.THERE) {
      goal = null;
      me.legs.stop();
    } else if (stands > 5) {
      // Nobody turns their back on it while they can't go anywhere
      me.mouse.at(from, 8);
      if (stands > 15) me.bag.hold(Fight.weapon(me));
    } else if (ticks < 12 && Steps.safe(me, me.getYRot() + 180) && far < 4) {
      // First a jump back, the way out comes to mind a bit later
      me.mouse.at(from, 8);
      me.keys.back = true;
    }
    return Result.GOING;
  }

  /** Another one right in the way is worse than the one behind them */
  private boolean news(Body me) {
    Mob danger = me.eyes().danger();
    if (danger == null) return false;
    double far = me.distanceTo(danger);
    if (far < me.distanceTo(from) - 3) from = danger;
    return known.add(danger) && far < 8;
  }

  private Goal where(Body me) {
    me.person.avoid(from);
    BlockPos spot = from.blockPosition();
    boolean swims = from.isInWater();
    // Nobody swims away from something that lives down there
    if (swims && me.afloat() && worse < 2) {
      return Goal.ashore(spot, me.terrain);
    }
    if (swims && armed() && worse == 0) {
      return Goal.hidden(from.getEyePosition(), me.terrain);
    }
    // Up here most of them don't get anyone
    boolean dry = swims && worse < 2 && !(from instanceof Creeper);
    // Nobody runs right past it, or into the next one
    List<Goal.Keep> others = new ArrayList<>();
    others.add(keep(me, from, 6));
    for (Mob mob : me.eyes().monsters()) {
      known.add(mob);
      if (mob != from) others.add(keep(me, mob, 4));
    }
    return Goal.escape(spot, distance + 2, others, dry, me.terrain);
  }

  private static Goal.Keep keep(Body me, LivingEntity who, int most) {
    BlockPos spot = who.blockPosition();
    double far = Math.sqrt(spot.distSqr(me.legs.feet()));
    double close = Mth.clamp(far - 1, 0, most);
    return new Goal.Keep(spot, close * close);
  }

  private boolean safe(Body me) {
    if (from.isInWater() && worse == 0) {
      if (me.afloat()) return false;
      if (armed()) return !me.hasLineOfSight(from);
    }
    return me.distanceTo(from) > distance;
  }

  /** Waiting for those to come closer is no good idea */
  private boolean shoots() {
    return from instanceof RangedAttackMob;
  }

  /** Those get thrown as far as anyone can see */
  private boolean armed() {
    return from.isHolding(Items.TRIDENT);
  }
}
