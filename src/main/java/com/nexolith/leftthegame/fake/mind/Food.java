package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameRules;

/** What's good to eat */
final class Food {

  /** Whether their hearts come back by themselves */
  static boolean heals(Body me) {
    var rules = me.level().getGameRules();
    boolean heals = rules.getBoolean(GameRules.RULE_NATURAL_REGENERATION);
    return heals && me.getFoodData().getFoodLevel() >= 18;
  }

  /** Nothing that makes them sick */
  static boolean any(Body me, ItemStack stack) {
    var food = stack.getFoodProperties(me);
    if (food == null) return false;
    return (
      stack.is(Items.CHICKEN) ||
      (food.effects().isEmpty() &&
        food.nutrition() > 1 &&
        !stack.is(Items.CHORUS_FRUIT))
    );
  }

  /** Better cooked first */
  static boolean raw(Body me, ItemStack stack) {
    return any(me, stack) && me
      .level()
      .getRecipeManager()
      .getRecipeFor(
        RecipeType.SMELTING,
        new SingleRecipeInput(stack),
        me.level()
      )
      .isPresent();
  }

  /** The best thing they carry. Worse things only if there's nothing else */
  @Nullable
  static Predicate<ItemStack> best(Body me, boolean starving) {
    ItemStack best = ItemStack.EMPTY;
    float most = 0;
    for (ItemStack stack : me.getInventory().items) {
      // Makes them sick, but that's better than nothing
      boolean rotten = stack.is(Items.ROTTEN_FLESH);
      if (stack.isEmpty() || (!rotten && !any(me, stack))) continue;
      boolean raw = !rotten && raw(me, stack);
      if ((rotten || raw) && !starving) continue;
      var food = stack.getFoodProperties(me);
      float good = food == null ? 0 : food.nutrition() + food.saturation();
      if (raw) good *= 0.1F;
      if (rotten) good *= 0.01F;
      if (good <= most) continue;
      most = good;
      best = stack;
    }
    if (best.isEmpty()) return null;
    var item = best.getItem();
    return stack -> stack.is(item);
  }
}
