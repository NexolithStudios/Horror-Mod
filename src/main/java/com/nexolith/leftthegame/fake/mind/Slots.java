package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import java.util.function.Predicate;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Moves things around in an open window with real clicks */
final class Slots {

  /** Where something from their own bag sits in this window, or -1 */
  static int find(Body me, Predicate<ItemStack> what) {
    for (Slot slot : me.containerMenu.slots) {
      if (slot.container != me.getInventory() || !slot.hasItem()) continue;
      if (what.test(slot.getItem())) return slot.index;
    }
    return -1;
  }

  /** Picks the stack up, drops one after the other and puts the rest back */
  static void put(Body me, int from, int to, int count) {
    AbstractContainerMenu menu = me.containerMenu;
    menu.clicked(from, 0, ClickType.PICKUP, me);
    for (int i = 0; i < count && !menu.getCarried().isEmpty(); i++) {
      menu.clicked(to, 1, ClickType.PICKUP, me);
    }
    menu.clicked(from, 0, ClickType.PICKUP, me);
  }

  static void take(Body me, int slot) {
    me.containerMenu.clicked(slot, 0, ClickType.QUICK_MOVE, me);
  }
}
