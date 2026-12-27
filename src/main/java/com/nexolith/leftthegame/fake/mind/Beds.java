package com.nexolith.leftthegame.fake.mind;

import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Red wool, red bed */
final class Beds {

  @Nullable
  static Item of(ItemStack wool) {
    var id = BuiltInRegistries.ITEM.getKey(wool.getItem());
    if (!id.getPath().endsWith("_wool")) return null;
    var bed = id.withPath(path -> path.replace("_wool", "_bed"));
    Item item = BuiltInRegistries.ITEM.get(bed);
    return item == Items.AIR ? null : item;
  }
}
