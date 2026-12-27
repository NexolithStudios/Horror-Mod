package com.nexolith.leftthegame.fake.body;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** What they carry, and how it gets into their hand */
public final class Bag {

  private static final int HOTBAR = Inventory.getSelectionSize();

  /** Nobody needs more stacks of these than that */
  private static final Map<Item, Integer> JUNK = Map.of(
    Items.COBBLESTONE,
    2,
    Items.DIRT,
    1,
    Items.COBBLED_DEEPSLATE,
    1,
    Items.RAW_COPPER,
    1,
    Items.DIORITE,
    0,
    Items.GRANITE,
    0,
    Items.ANDESITE,
    0,
    Items.TUFF,
    0,
    Items.GRAVEL,
    0,
    Items.ROTTEN_FLESH,
    0
  );

  private final Body body;
  private int swap;

  Bag(Body body) {
    this.body = body;
  }

  void tick() {
    if (swap > 0) swap--;
  }

  private Inventory all() {
    return body.getInventory();
  }

  public int count(Predicate<ItemStack> what) {
    int count = 0;
    for (ItemStack stack : all().items) {
      if (!stack.isEmpty() && what.test(stack)) count += stack.getCount();
    }
    return count;
  }

  public int count(Item item) {
    return count(stack -> stack.is(item));
  }

  public int count(TagKey<Item> tag) {
    return count(stack -> stack.is(tag));
  }

  public boolean has(Predicate<ItemStack> what) {
    return find(what) >= 0;
  }

  /** The slot it's in, the hand and the hotbar first */
  public int find(Predicate<ItemStack> what) {
    var items = all().items;
    ItemStack hand = items.get(all().selected);
    if (!hand.isEmpty() && what.test(hand)) return all().selected;
    for (int i = 0; i < items.size(); i++) {
      if (!items.get(i).isEmpty() && what.test(items.get(i))) return i;
    }
    return -1;
  }

  /** Changes whenever something comes in or goes out */
  public int sum() {
    int sum = 0;
    for (ItemStack stack : all().items) {
      sum += stack.getCount() * stack.getItem().hashCode();
    }
    return sum;
  }

  public int free() {
    int free = 0;
    for (ItemStack stack : all().items) if (stack.isEmpty()) free++;
    return free;
  }

  /** A stack they don't need, or -1 */
  public int junk() {
    Map<Item, Integer> seen = new HashMap<>();
    var items = all().items;
    for (int i = 0; i < items.size(); i++) {
      Item item = items.get(i).getItem();
      Integer keep = JUNK.get(item);
      if (keep == null) continue;
      if (seen.merge(item, 1, Integer::sum) > keep) return i;
    }
    return -1;
  }

  /** To close a hole or to climb out of one */
  public static boolean rubble(ItemStack stack) {
    return (
      stack.is(Items.COBBLESTONE) ||
      stack.is(Items.COBBLED_DEEPSLATE) ||
      stack.is(Items.DIRT)
    );
  }

  /** Nobody goes back for these */
  public static boolean worthless(ItemStack stack) {
    return JUNK.containsKey(stack.getItem());
  }

  /** Throws a stack of junk away, false if there's none */
  public boolean toss() {
    int slot = junk();
    if (slot < 0) return false;
    body.drop(all().items.get(slot), false, true);
    all().items.set(slot, ItemStack.EMPTY);
    body.swing(InteractionHand.MAIN_HAND);
    return true;
  }

  /** True once it's in the hand, which takes a moment */
  public boolean hold(Predicate<ItemStack> what) {
    int slot = find(what);
    return slot < 0 || hold(slot);
  }

  /** Slot -1 is fine with whatever they hold */
  public boolean hold(int slot) {
    if (swap > 0) return false;
    if (slot < 0 || slot == all().selected) return true;
    if (slot >= HOTBAR) {
      // Needs the inventory screen, and nobody walks with that open
      int to = spare();
      body.screen(8 + body.getRandom().nextInt(14));
      body.inventoryMenu.clicked(slot, to, ClickType.SWAP, body);
      slot = to;
    }
    all().selected = slot;
    swap = 3 + body.getRandom().nextInt(5);
    return false;
  }

  /** The hotbar slot they'd miss the least */
  private int spare() {
    var items = all().items;
    int best = all().selected;
    int worth = Integer.MAX_VALUE;
    for (int i = 0; i < HOTBAR; i++) {
      ItemStack stack = items.get(i);
      if (stack.isEmpty()) return i;
      boolean needed =
        stack.isDamageableItem() || stack.getFoodProperties(body) != null;
      int value = needed ? 1000 : stack.getCount();
      if (value < worth) {
        worth = value;
        best = i;
      }
    }
    return best;
  }

  /** Below 0 means a bare hand does it as well */
  int toolFor(BlockState state) {
    var items = all().items;
    int best = -1;
    float most = 1;
    boolean drops = !state.requiresCorrectToolForDrops();
    for (int i = 0; i < items.size(); i++) {
      ItemStack stack = items.get(i);
      if (stack.isEmpty()) continue;
      float speed = stack.getDestroySpeed(state);
      if (!drops && !stack.isCorrectToolForDrops(state)) speed *= 0.3F;
      // A sword isn't for digging, even if it cuts leaves
      if (stack.is(ItemTags.SWORDS) && !state.is(Blocks.COBWEB)) continue;
      if (speed > most) {
        most = speed;
        best = i;
      }
    }
    return best;
  }

  float digTicks(BlockState state, float hard) {
    int slot = toolFor(state);
    ItemStack tool = slot < 0 ? ItemStack.EMPTY : all().items.get(slot);
    float speed = tool.isEmpty() ? 1 : tool.getDestroySpeed(state);
    boolean drops =
      !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
    // Bare hands against stone, only if there's nothing else to do
    return Mth.ceil((hard * (drops ? 30 : 300)) / speed);
  }
}
