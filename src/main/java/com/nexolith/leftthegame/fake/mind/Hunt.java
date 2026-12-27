package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.memory.Built;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Dinner, and wool for a bed */
final class Hunt implements Job {

  private final Predicate<Body> enough;
  private final Predicate<Animal> prey;
  private int hunted;
  @Nullable
  private Animal last;

  private Hunt(Predicate<Body> enough, Predicate<Animal> prey) {
    this.enough = enough;
    this.prey = prey;
  }

  static Hunt food(int count) {
    return new Hunt(
      me -> me.bag.count(stack -> Food.any(me, stack)) >= count,
      animal ->
        animal instanceof Cow ||
        animal instanceof Pig ||
        animal instanceof Sheep ||
        animal instanceof Chicken ||
        animal instanceof Rabbit
    );
  }

  static Hunt wool() {
    return new Hunt(Hunt::enoughWool, animal -> animal instanceof Sheep);
  }

  /** Three of the same color, or it won't be a bed */
  static boolean enoughWool(Body me) {
    for (ItemStack stack : me.getInventory().items) {
      if (stack.is(ItemTags.WOOL) && me.bag.count(stack.getItem()) >= 3) {
        return true;
      }
    }
    return false;
  }

  static boolean around(Body me, Hunt hunt) {
    return hunt.nearest(me) != null;
  }

  @Override
  public Act next(Body me, boolean worked) {
    if (!worked && last != null) me.eyes().giveUp(last);
    boolean killed = worked && last != null;
    last = null;
    // It takes a moment until there's something to pick up
    if (killed) return Do.pause(8);
    var drop = me.eyes().drop(8, item ->
      Food.any(me, item.getItem()) ||
      item.getItem().is(ItemTags.WOOL) ||
      item.getItem().is(Items.LEATHER) ||
      item.getItem().is(Items.FEATHER)
    );
    if (drop != null) return new Fetch(drop);
    if (enough.test(me) || hunted > 7) return null;
    Animal next = nearest(me);
    if (next == null) return null;
    hunted++;
    last = next;
    return new Fight(next);
  }

  /** Never the ones that belong to somebody */
  @Nullable
  private Animal nearest(Body me) {
    return me.eyes().animal(Animal.class, 40, animal ->
      prey.test(animal) &&
      !animal.isBaby() &&
      !animal.hasCustomName() &&
      !animal.isLeashed() &&
      !Built.near(me.serverLevel(), animal.blockPosition())
    );
  }
}
