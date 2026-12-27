package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Crafts a few things in one go, and gets a table for it if they need one */
final class Make implements Job {

  record Wish(Item item, int count) {}

  private final List<Wish> wishes;
  private int fails;
  private int moves;
  private boolean going;
  private boolean leaves;
  @Nullable
  private BlockPos placed;

  Make(List<Wish> wishes) {
    this.wishes = wishes;
  }

  /** One more than they have, a worn one doesn't help */
  static Make one(Body me, Item item) {
    return new Make(List.of(new Wish(item, me.bag.count(item) + 1)));
  }

  /** There's one close by, one in the bag or enough wood for one */
  static boolean table(Body me) {
    BlockPos last = me.person.notes.table;
    return (
      me.bag.count(Items.CRAFTING_TABLE) > 0 ||
      known(me, last, Blocks.CRAFTING_TABLE, 24) != null ||
      !Recipes.plan(me, Items.CRAFTING_TABLE, 1).isEmpty()
    );
  }

  @Override
  public Act next(Body me, boolean worked) {
    if (!worked && ++fails > 4) return null;
    var notes = me.person.notes;
    if (!worked && going) me.eyes().giveUp(notes.table);
    if (!worked && placed != null) me.eyes().giveUp(placed);
    going = false;
    placed = null;
    // Whatever comes out of it needs a place to go
    if (me.bag.free() < 3 && me.bag.junk() >= 0) return Do.toss();
    List<RecipeHolder<CraftingRecipe>> steps = new ArrayList<>();
    for (Wish wish : wishes) {
      // One after the other, the first may use up what the second needs
      steps.addAll(Recipes.plan(me, wish.item, wish.count));
      if (!steps.isEmpty()) break;
    }
    if (steps.isEmpty()) return leave(me);
    boolean big = steps.stream().anyMatch(Recipes::needsTable);
    if (!big || me.containerMenu instanceof CraftingMenu) {
      return new Clicks(steps);
    }
    BlockPos table = known(me, notes.table, Blocks.CRAFTING_TABLE, 24);
    if (table != null) {
      if (me.hands.reaches(table)) return Do.use(table);
      // A new one is quicker than a long way back
      boolean far = !table.closerToCenterThan(me.position(), 10);
      if (!far || !Recipes.can(me, Items.CRAFTING_TABLE)) {
        going = true;
        return Do.reach(table, false);
      }
    }
    if (me.bag.count(Items.CRAFTING_TABLE) == 0) {
      var first = Recipes.plan(me, Items.CRAFTING_TABLE, 1);
      return first.isEmpty() ? null : new Clicks(first);
    }
    BlockPos spot = Spots.free(me);
    if (spot == null) return Spots.further(me, ++moves);
    notes.table = placed = spot;
    return Do.place(spot, stack -> stack.is(Items.CRAFTING_TABLE));
  }

  /** Still there and not too far to go back */
  @Nullable
  static BlockPos known(
    Body me,
    @Nullable BlockPos pos,
    Block block,
    double far
  ) {
    if (pos == null || !pos.closerToCenterThan(me.position(), far)) return null;
    BlockState state = me.terrain.state(pos);
    if (state == null || !state.is(block) || me.eyes().gaveUp(pos)) {
      return null;
    }
    return pos;
  }

  /** Whoever knows the game well takes the table along */
  @Nullable
  private Act leave(Body me) {
    if (me.containerMenu instanceof CraftingMenu) {
      return Do.now(it -> {
        it.closeContainer();
        return true;
      });
    }
    BlockPos last = me.person.notes.table;
    BlockPos table = known(me, last, Blocks.CRAFTING_TABLE, 10);
    if (leaves || table == null || me.habits.skill() < 0.45F) return null;
    leaves = true;
    return me.hands.reaches(table) ? Do.dig(table) : null;
  }

  /** Clicks through the recipe book, with the hands off the keys */
  private static final class Clicks implements Act {

    private final List<RecipeHolder<CraftingRecipe>> steps;
    private boolean open;

    Clicks(List<RecipeHolder<CraftingRecipe>> steps) {
      this.steps = new ArrayList<>(steps);
    }

    @Override
    public Result tick(Body me) {
      var random = me.getRandom();
      if (!open) {
        open = true;
        me.screen(12 + random.nextInt(20));
        return Result.GOING;
      }
      if (steps.isEmpty()) return Result.DONE;
      // Whatever doesn't fit in the small one waits for a table
      if (
        Recipes.needsTable(steps.getFirst()) &&
        !(me.containerMenu instanceof CraftingMenu)
      ) {
        return Result.FAILED;
      }
      if (!Recipes.craft(me, steps.removeFirst())) return Result.FAILED;
      me.screen(7 + random.nextInt(16));
      return Result.GOING;
    }
  }
}
