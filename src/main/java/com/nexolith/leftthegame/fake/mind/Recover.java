package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Bag;
import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Legs.Pace;
import net.minecraft.core.BlockPos;

/** Back to where they died, everything they had lies there */
final class Recover implements Job {

  private int tries;
  private int fails;
  private int found;
  private int had = -1;
  private float health;
  /** What the way there took from them until now */
  private float cost;
  private int hits;
  private int rests;
  private boolean tired;

  @Override
  public Act next(Body me, boolean worked) {
    var notes = me.person.notes;
    BlockPos lost = notes.lost;
    if (lost == null) return null;
    if (had < 0) had = things(me);
    // Whatever came up on the way, that's where they still want to go
    boolean there = lost.closerToCenterThan(me.position(), found > 0 ? 12 : 4);
    if (!worked && tired) {
      // No land around here to get some rest
      rests = 99;
    } else if (!worked) {
      fails++;
    } else if (there) {
      fails = 0;
    }
    // Something over there hurts every time, and nothing's worth that
    float hurt = health - me.getHealth();
    if (hurt > 0) cost += hurt;
    if (hurt > 4) hits++;
    health = me.getHealth();
    var who = me.getLastHurtByMob();
    boolean swims = who != null && who.isInWater();
    // Unless they made it, and nothing is left there
    boolean safe = there && me.eyes().danger() == null;
    if (!safe && (hits > 1 || swims) && cost >= health) fails = 2;
    tired = !there && fails < 2 && tired(me);
    if (tired) return rest(me);
    if (!there && fails < 2 && ++tries < 8) {
      // Too far, or it was in the lava anyway
      if (!lost.closerToCenterThan(me.position(), 250)) {
        notes.lost = null;
        return null;
      }
      // With their hands if there's no other way, but not half a mountain
      boolean close = lost.closerToCenterThan(me.position(), 16);
      boolean dig = me.bag.has(Mine.PICKAXE) || (fails > 0 && close);
      return Do.walk(Goal.near(lost, 2), Pace.NORMAL, dig);
    }
    var drop = fails < 2 ? me.eyes().lost(9) : null;
    if (drop == null || ++found > 40) {
      notes.lost = null;
      boolean back = things(me) > had;
      // A flower they picked up on the way is nothing to be happy about
      if (found > 0 || !back) {
        me.mind.talk.maybe(back ? "found" : "gone", 0.6F);
      }
      return null;
    }
    // From now on some of it is in their bag, and the rest isn't worth as much
    notes.worth = 0;
    return new Fetch(drop);
  }

  /** Few hearts left, and they get better by themselves */
  private boolean tired(Body me) {
    int enough = cost > 6 ? 16 : 10;
    return Food.heals(me) && me.getHealth() < enough && ++rests < 17;
  }

  @Override
  public boolean waits() {
    return tired;
  }

  private static Act rest(Body me) {
    if (me.afloat()) return Do.digTo(Goal.shore(me.terrain));
    Act leave = Do.leave(me);
    if (leave != null) return leave;
    return Do.pause(40 + me.getRandom().nextInt(40));
  }

  /** Everything but what they dig up on the way */
  private static int things(Body me) {
    return me.bag.count(stack -> !Bag.rubble(stack));
  }
}
