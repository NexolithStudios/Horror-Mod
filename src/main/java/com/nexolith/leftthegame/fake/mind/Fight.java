package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import com.nexolith.leftthegame.fake.way.Legs;
import com.nexolith.leftthegame.fake.way.Legs.Pace;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;

/** Runs up to someone and hits until it's over, monsters and dinner alike */
final class Fight implements Act {

  private final LivingEntity target;
  private Goal goal;
  private int ticks;
  private int hidden;

  Fight(LivingEntity target) {
    this.target = target;
  }

  @Override
  public Result tick(Body me) {
    if (!target.isAlive()) return Result.DONE;
    double far = me.distanceTo(target);
    boolean evil = target instanceof Enemy;
    // Nobody dives after a monster
    if (evil && far > 6 && target.isUnderWater()) return Result.DONE;
    // Dinner is worth a longer walk
    int most = evil ? 24 : 48;
    if (++ticks > 900 || far > most || target.level() != me.level()) {
      return Result.FAILED;
    }
    me.bag.hold(weapon(me));
    boolean seen = me.hasLineOfSight(target);
    hidden = seen ? 0 : hidden + 1;
    double high = target.getY() - me.getY();
    if (far > 4 || hidden > 5 || Math.abs(high) > 1.3) return follow(me);
    me.legs.stop();
    goal = null;
    me.mouse.at(target, 3);
    float ready = me.getAttackStrengthScale(0.5F);
    move(me, far, ready);
    // Those who know the game wait until every hit counts
    float patience = evil ? me.habits.skill() : 0;
    me.hands.hit(target, ready >= 0.75F + 0.24F * patience);
    return Result.GOING;
  }

  /** Hardly any hearts left, and the other one isn't nearly done */
  boolean losing(Body me) {
    float low = 8 - 4 * me.habits.skill();
    boolean hurt = me.getHealth() <= low && target.getHealth() > 5;
    return hurt && target instanceof Enemy;
  }

  Flee run() {
    return new Flee(target, 20);
  }

  private Result follow(Body me) {
    BlockPos spot = target.blockPosition();
    if (goal == null || (ticks % 10 == 0 && !goal.reached(spot))) {
      goal = Goal.near(spot, 1.5F);
    }
    Pace pace = target instanceof Enemy ? Pace.RUN : Pace.NORMAL;
    Legs.State state = me.legs.go(goal, pace, false);
    if (state == Legs.State.LOST) return Result.FAILED;
    if (state == Legs.State.THERE) {
      goal = null;
      me.legs.stop();
      if (hidden > 60) return Result.FAILED;
    }
    return Result.GOING;
  }

  private void move(Body me, double far, float ready) {
    var keys = me.keys;
    boolean good = me.habits.skill() > 0.5F;
    if (target instanceof Creeper creeper && creeper.getSwellDir() > 0) {
      keys.back = true;
      return;
    }
    // A step back while the weapon isn't ready yet
    if (target instanceof Enemy && good && ready < 0.6F && far < 2.6) {
      keys.back = Steps.clear(me, me.getYRot() + 180);
    } else if (far > 2 && Steps.safe(me, me.getYRot())) {
      keys.forward = true;
      keys.sprint = far > 2.8;
    }
    if (good && target instanceof Enemy && far < 4 && (ticks / 25) % 3 != 0) {
      boolean left = (ticks / 40) % 2 == 0;
      if (Steps.clear(me, me.getYRot() + (left ? -90 : 90))) {
        keys.left = left;
        keys.right = !left;
      }
    }
    keys.jump =
      me.isInWater() || (me.horizontalCollision && me.onGround() && far > 1.5);
  }

  /** The slot with whatever hurts most, a bare hand is fine too */
  static int weapon(Body me) {
    int best = -1;
    double most = 1.5;
    var items = me.getInventory().items;
    for (int i = 0; i < items.size(); i++) {
      double hurts = damage(items.get(i));
      if (hurts <= most) continue;
      most = hurts;
      best = i;
    }
    return best;
  }

  private static double damage(ItemStack stack) {
    if (stack.isEmpty() || !stack.isDamageableItem()) return 0;
    double[] sum = new double[1];
    stack
      .getAttributeModifiers()
      .modifiers()
      .forEach(entry -> {
        if (entry.attribute().is(Attributes.ATTACK_DAMAGE)) {
          sum[0] += entry.modifier().amount();
        }
      });
    // Axes hit hard but slowly
    return stack.is(ItemTags.SWORDS) ? sum[0] + 4 : sum[0];
  }
}
