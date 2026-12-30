package com.nexolith.leftthegame.fake.job;

import com.nexolith.leftthegame.fake.FakePlayer;
import java.util.List;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.Tags;

/** Something they want, and what it costs */
public record Goal(Item item, int many, TagKey<Item> from, int cost) {
  private static final TagKey<Item> STONE = Tags.Items.COBBLESTONES;
  private static final TagKey<Item> IRON = Tags.Items.RAW_MATERIALS_IRON;

  /** From first to last. When they lose something they start over */
  public static final List<Goal> ALL = List.of(
    new Goal(Items.CRAFTING_TABLE, 1, ItemTags.LOGS, 1),
    new Goal(Items.WOODEN_PICKAXE, 1, ItemTags.LOGS, 2),
    new Goal(Items.STONE_PICKAXE, 1, STONE, 3),
    new Goal(Items.STONE_SWORD, 1, STONE, 2),
    new Goal(Items.STONE_AXE, 1, STONE, 3),
    new Goal(Items.TORCH, 16, ItemTags.LOGS, 3),
    new Goal(Items.WHITE_BED, 1, ItemTags.WOOL, 3),
    new Goal(Items.FURNACE, 1, STONE, 8),
    new Goal(Items.IRON_PICKAXE, 1, IRON, 3),
    new Goal(Items.IRON_SWORD, 1, IRON, 2),
    new Goal(Items.IRON_CHESTPLATE, 1, IRON, 8),
    new Goal(Items.IRON_HELMET, 1, IRON, 5),
    new Goal(Items.IRON_LEGGINGS, 1, IRON, 7),
    new Goal(Items.IRON_BOOTS, 1, IRON, 4)
  );

  /** Better tools count too */
  public boolean owned(FakePlayer me) {
    return me
      .getInventory()
      .contains(
        stack ->
          stack.is(item) ||
          (item instanceof TieredItem tool &&
            stack.getItem().getClass() == item.getClass() &&
            stack.getMaxDamage() > tool.getTier().getUses())
      );
  }

  public boolean paid(FakePlayer me) {
    return me.count(from) >= cost;
  }

  /** What it's made on. The crafting table itself doesn't need anything */
  Block table() {
    if (this == ALL.getFirst()) return null;
    return from == IRON ? Blocks.FURNACE : Blocks.CRAFTING_TABLE;
  }

  /** How they get it, or null when they can't yet */
  public Job next(FakePlayer me) {
    Block table = table();
    if (paid(me)) {
      boolean ready = table == null || me.count(table.asItem()) > 0;
      return ready ? Craft.start(me, table) : null;
    }
    if (from == ItemTags.LOGS) return new Job("chop", new Chop(me)::tick);
    if (from == ItemTags.WOOL) return Errands.hunt(me, EntityType.SHEEP);
    // Stone needs a pickaxe, and iron needs a better one
    if (!ALL.get(from == IRON ? 2 : 1).owned(me)) return null;
    var block =
      from == IRON ? BlockTags.IRON_ORES : BlockTags.BASE_STONE_OVERWORLD;
    return new Job(
      "mine",
      new Mine(me, block, from, from == IRON ? 5 : 18)::tick
    );
  }

  void make(FakePlayer me) {
    me.getInventory().clearOrCountMatchingItems(
      stack -> stack.is(from),
      cost,
      me.inventoryMenu.getCraftSlots()
    );
    ItemStack made = new ItemStack(item, many);
    var slot = me.getEquipmentSlotForItem(made);
    if (slot.isArmor()) me.setItemSlot(slot, made);
    else if (item == Items.TORCH) me.setItemInHand(
      InteractionHand.OFF_HAND,
      made
    );
    else me.getInventory().add(made);
  }
}
