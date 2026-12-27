package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;

/** Puts something into a furnace, or comes back later to take it out */
final class Cook implements Job {

  /** For one thing */
  private static final int TICKS = 200;
  private static final List<TagKey<Item>> FUEL = List.of(
    ItemTags.COALS,
    ItemTags.PLANKS,
    ItemTags.LOGS_THAT_BURN,
    ItemTags.SAPLINGS
  );

  /** Null if it's already in there */
  @Nullable
  private final Predicate<ItemStack> what;
  private final int most;
  private int fails;
  private int moves;
  private boolean done;
  private boolean going;
  @Nullable
  private BlockPos placed;

  private Cook(@Nullable Predicate<ItemStack> what, int most) {
    this.what = what;
    this.most = most;
  }

  static Cook start(Predicate<ItemStack> what, int most) {
    return new Cook(what, most);
  }

  static Cook collect() {
    return new Cook(null, 0);
  }

  @Override
  public Act next(Body me, boolean worked) {
    var notes = me.person.notes;
    if (!worked && ++fails > 3) {
      if (what == null) notes.ready = 0;
      return null;
    }
    if (me.containerMenu instanceof AbstractFurnaceMenu) {
      return Do.now(what == null ? this::empty : this::fill);
    }
    if (!worked && going) me.eyes().giveUp(notes.furnace);
    if (!worked && placed != null) me.eyes().giveUp(placed);
    going = false;
    placed = null;
    BlockPos furnace = Make.known(
      me,
      notes.furnace,
      Blocks.FURNACE,
      what == null ? Plan.FAR : 24
    );
    if (done) {
      // Some leave them standing around everywhere
      boolean takes = what == null && me.habits.skill() >= 0.3F;
      if (!takes || furnace == null) return null;
      return me.hands.reaches(furnace) ? Do.dig(furnace) : null;
    }
    if (furnace == null) {
      if (what == null) notes.ready = 0;
      if (what == null || me.bag.count(Items.FURNACE) == 0) return null;
      BlockPos spot = Spots.free(me);
      if (spot == null) return Spots.further(me, ++moves);
      notes.furnace = placed = spot;
      return Do.place(spot, stack -> stack.is(Items.FURNACE));
    }
    if (me.hands.reaches(furnace)) return Do.use(furnace);
    going = true;
    return Do.reach(furnace, false);
  }

  private boolean fill(Body me) {
    me.screen(15 + me.getRandom().nextInt(20));
    var menu = me.containerMenu;
    int raw = Slots.find(me, what);
    int count = raw < 0
      ? 0
      : Math.min(most, menu.getSlot(raw).getItem().getCount());
    int fuel = fuel(me, count);
    // Somebody else may be using it by now
    boolean taken = menu.getSlot(0).hasItem() || menu.getSlot(2).hasItem();
    if (taken) me.eyes().giveUp(me.person.notes.furnace);
    if (taken || fuel < 0) {
      me.closeContainer();
      return false;
    }
    ItemStack burning = menu.getSlot(fuel).getItem();
    count = Math.min(count, lasts(burning));
    int pieces = Mth.ceil((count * TICKS) / (float) burns(burning));
    Slots.put(me, raw, 0, count);
    Slots.put(me, fuel, 1, pieces);
    me.closeContainer();
    me.person.notes.ready = me.level().getGameTime() + count * TICKS + 20;
    done = true;
    return true;
  }

  /** The first kind there's enough of, or whatever lasts longest */
  private static int fuel(Body me, int count) {
    int best = -1;
    int most = 0;
    for (var kind : FUEL) {
      for (Slot slot : me.containerMenu.slots) {
        if (slot.container != me.getInventory()) continue;
        ItemStack stack = slot.getItem();
        int lasts = stack.is(kind) ? Math.min(count, lasts(stack)) : 0;
        if (lasts <= most) continue;
        most = lasts;
        best = slot.index;
      }
    }
    return best;
  }

  /** Something to burn that lasts for at least one of them */
  static boolean fuels(ItemStack stack) {
    return FUEL.stream().anyMatch(stack::is) && lasts(stack) > 0;
  }

  private static int burns(ItemStack stack) {
    return stack.getBurnTime(RecipeType.SMELTING);
  }

  /** How many things this stack is good for */
  private static int lasts(ItemStack stack) {
    return (stack.getCount() * burns(stack)) / TICKS;
  }

  private boolean empty(Body me) {
    me.screen(10 + me.getRandom().nextInt(15));
    Slots.take(me, 2);
    Slots.take(me, 0);
    Slots.take(me, 1);
    me.closeContainer();
    me.person.notes.ready = 0;
    done = true;
    return true;
  }
}
