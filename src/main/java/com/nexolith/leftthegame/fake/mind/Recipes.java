package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

/** What can be made out of the things in the bag, like the recipe book does */
final class Recipes {

  /** As many as possible, planks and sticks included. Empty if it's none */
  static List<RecipeHolder<CraftingRecipe>> plan(
    Body me,
    Item wish,
    int count
  ) {
    Map<Item, Integer> have = new HashMap<>();
    for (ItemStack stack : me.getInventory().items) {
      have.merge(stack.getItem(), stack.getCount(), Integer::sum);
    }
    List<RecipeHolder<CraftingRecipe>> steps = new ArrayList<>();
    while (have.getOrDefault(wish, 0) < count) {
      if (!make(me, wish, have, steps, 0)) break;
    }
    return steps;
  }

  /** One more of these, with a table if it takes one */
  static boolean can(Body me, Item wish) {
    var steps = plan(me, wish, me.bag.count(wish) + 1);
    if (steps.isEmpty()) return false;
    return steps.stream().noneMatch(Recipes::needsTable) || Make.table(me);
  }

  private static boolean make(
    Body me,
    Item wish,
    Map<Item, Integer> have,
    List<RecipeHolder<CraftingRecipe>> steps,
    int depth
  ) {
    for (var recipe : recipes(me, wish)) {
      Map<Item, Integer> left = new HashMap<>(have);
      List<RecipeHolder<CraftingRecipe>> before = new ArrayList<>();
      if (!take(me, recipe.value(), left, before, depth)) continue;
      ItemStack result = result(me, recipe.value());
      left.merge(wish, result.getCount(), Integer::sum);
      have.clear();
      have.putAll(left);
      steps.addAll(before);
      steps.add(recipe);
      return true;
    }
    return false;
  }

  private static boolean take(
    Body me,
    CraftingRecipe recipe,
    Map<Item, Integer> left,
    List<RecipeHolder<CraftingRecipe>> before,
    int depth
  ) {
    for (Ingredient part : recipe.getIngredients()) {
      if (part.isEmpty()) continue;
      Item use = null;
      int most = 0;
      for (ItemStack option : part.getItems()) {
        int count = left.getOrDefault(option.getItem(), 0);
        if (count <= most) continue;
        most = count;
        use = option.getItem();
      }
      // Only wood gets worked on along the way
      if (use == null && depth < 2) {
        for (ItemStack option : part.getItems()) {
          if (!option.is(ItemTags.PLANKS) && !option.is(Items.STICK)) continue;
          if (!make(me, option.getItem(), left, before, depth + 1)) continue;
          use = option.getItem();
          break;
        }
      }
      if (use == null) return false;
      left.merge(use, -1, Integer::sum);
    }
    return true;
  }

  private static List<RecipeHolder<CraftingRecipe>> recipes(
    Body me,
    Item wish
  ) {
    return me.server
      .getRecipeManager()
      .getAllRecipesFor(RecipeType.CRAFTING)
      .stream()
      .filter(recipe -> !recipe.value().isSpecial())
      .filter(recipe -> !recipe.value().getIngredients().isEmpty())
      .filter(recipe -> result(me, recipe.value()).is(wish))
      .toList();
  }

  private static ItemStack result(Body me, CraftingRecipe recipe) {
    return recipe.getResultItem(me.registryAccess());
  }

  /** Too big for the four slots in the inventory */
  static boolean needsTable(RecipeHolder<CraftingRecipe> recipe) {
    return !recipe.value().canCraftInDimensions(2, 2);
  }

  /** One click in the recipe book and one on the result */
  static boolean craft(Body me, RecipeHolder<CraftingRecipe> recipe) {
    if (!(me.containerMenu instanceof RecipeBookMenu<?, ?> menu)) return false;
    me.awardRecipes(List.of(recipe));
    menu.handlePlacement(false, recipe, me);
    var result = menu.getSlot(menu.getResultSlotIndex());
    if (!result.hasItem()) return false;
    menu.clicked(menu.getResultSlotIndex(), 0, ClickType.QUICK_MOVE, me);
    // Still there if the bag is full
    return !result.hasItem();
  }
}
