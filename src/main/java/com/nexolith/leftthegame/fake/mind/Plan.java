package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Bag;
import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.Tags;

/**
 * What to do next, the way everybody plays: wood, stone, food, a bed, iron.
 * It only looks at what they have, so nothing has to be remembered.
 */
final class Plan {

  /** They still come back for their things from this far away */
  static final int FAR = 80;

  private static final List<Item> IRON_THINGS = List.of(
    Items.IRON_PICKAXE,
    Items.SHIELD,
    Items.IRON_SWORD,
    Items.IRON_CHESTPLATE,
    Items.IRON_HELMET,
    Items.IRON_LEGGINGS,
    Items.IRON_BOOTS
  );

  private final Body me;
  private final Bag bag;
  private final RandomSource random;

  /** How often they went looking for animals, and when they'll do it again */
  private int searched;
  private long searchAgain;
  /** How often they went to say hi, and when they'll try it again */
  private int greets;
  private long greetAgain;
  /** The last night they went to bed on their own */
  private long tried = -1;
  /** The furnace they already dug around for */
  private long dug;
  /** Breaks they took down there because it's night */
  private int waited;
  /** Hearts they had when they last sat down to get better */
  private float health;

  Plan(Body me) {
    this.me = me;
    bag = me.bag;
    random = me.getRandom();
  }

  /** Bored means the last idea led to nothing */
  Job next(boolean bored) {
    forget();
    if (bored) return bored();
    if (me.isEyeInFluid(FluidTags.WATER)) return new Once(Do.breathe());
    if (me.afloat()) return new Once(Do.digTo(Goal.shore(me.terrain)));
    // Nothing new would fit in there
    if (bag.free() < 2 && bag.junk() >= 0) return new Once(Do.toss());
    // Only takes a few seconds, and without one everything's slow
    Job job = pickaxe() < 0 && canPick() ? tools() : first();
    if (job == null && heals()) {
      boolean hides = dark(me) && !below() && Hide.hole(me) != null;
      job = hides ? new Hide() : new Rest(120 + random.nextInt(80));
    }
    if (job == null && Mine.outOfTorches(me)) job = torches();
    if (job == null) job = tools();
    if (job == null && needsFood()) job = cook(1);
    if (job == null) job = evening();
    if (job == null && !dark(me)) job = animals();
    if (job == null) job = cook(2);
    if (job == null) job = comfort();
    if (job == null) job = deeper();
    return job;
  }

  /** Hardly any hearts left, but they come back by themselves */
  private boolean heals() {
    float now = me.getHealth();
    boolean better = now != health;
    health = now;
    return better && now < 8 && Food.heals(me);
  }

  /** What stands there after they took theirs along is somebody else's */
  private void forget() {
    var notes = me.person.notes;
    if (gone(notes.table, Tags.Blocks.PLAYER_WORKSTATIONS_CRAFTING_TABLES)) {
      notes.table = null;
    }
    if (gone(notes.furnace, Tags.Blocks.PLAYER_WORKSTATIONS_FURNACES)) {
      notes.furnace = null;
    }
    if (gone(notes.bed, BlockTags.BEDS)) notes.bed = null;
  }

  private boolean gone(@Nullable BlockPos pos, TagKey<Block> kind) {
    var state = pos == null ? null : me.terrain.state(pos);
    return state != null && !state.is(kind);
  }

  /** Somewhere else */
  private Job bored() {
    if (below() && (waits() || random.nextInt(4) > 0)) return up();
    boolean hides = dark(me) && !me.afloat() && random.nextBoolean();
    return hides ? new Hide() : new Explore(it -> false);
  }

  /** Died this night already, once is enough */
  private boolean scared() {
    return me.person.notes.died == night();
  }

  /** Not everyone dares to leave the mine at night */
  private boolean waits() {
    return dark(me) && (scared() || me.habits.skill() < 0.5F);
  }

  private boolean needsFood() {
    return me.getFoodData().getFoodLevel() < 15 || me.getHealth() < 14;
  }

  /** Things that can't wait */
  @Nullable
  private Job first() {
    var own = me.eyes().drop(5, item -> furniture(item.getItem()));
    if (own != null) return new Once(new Fetch(own));
    BlockPos lost = me.person.notes.lost;
    float hearts = me.getHealth();
    if (
      lost != null &&
      // Whatever got them is still there
      hearts > 6 &&
      (!dark(me) || lost.closerToCenterThan(me.position(), 60))
    ) {
      return new Recover();
    }
    long now = me.level().getGameTime();
    boolean fit = hearts > 10;
    if (fit && !me.person.greeted && greets < 4 && now >= greetAgain) {
      greetAgain = now + 1200;
      // New here, so they look for you even if it's far
      boolean first = me.person.notes.home == null;
      ServerPlayer friend = someone(first ? 600 : 200);
      if (friend != null && (first || !below())) {
        greets++;
        return new Visit(friend);
      }
    }
    if (better() >= 0) return new Once(this::dress);
    if (dark(me)) {
      boolean together = someoneSleeps(me);
      if (canSleep() && (together || night() != tried)) {
        tried = night();
        if (!together) me.mind.talk.maybe("bed", 0.3F);
        return new Sleep();
      }
      // Nothing in the bag yet and nothing to get: into the ground
      boolean hides =
        scared() || (me.habits.skill() < 0.4F && !treeWithin(24));
      boolean empty =
        pickaxe() < 0 && !Recipes.can(me, Items.WOODEN_PICKAXE);
      if (empty && hides && !below()) return new Hide();
    }
    return stove();
  }

  /** Stays close to the furnace until everything in there is done */
  @Nullable
  private Job stove() {
    if (!cooking()) return null;
    long left = me.person.notes.ready - me.level().getGameTime();
    if (left <= 0) return Cook.collect();
    if (left > 300 && dark(me)) return null;
    BlockPos tree = left > 250 ? me.eyes().tree() : null;
    if (tree != null && tree.closerToCenterThan(me.position(), 24)) {
      return new Chop(bag.count(ItemTags.LOGS) + 3);
    }
    if (left > 200 && !dark(me) && !below() && random.nextBoolean()) {
      return new Stroll(me.person.notes.furnace);
    }
    long ready = me.person.notes.ready;
    if (left > 400 && ready != dug && below() && pickaxe() >= 0) {
      // Digs around a bit, with enough time for the way back
      dug = ready;
      return new Mine(
        it -> it.level().getGameTime() > ready - 200,
        me.getBlockY(),
        false
      );
    }
    return new Rest((int) Math.min(left, 100 + random.nextInt(150)));
  }

  private boolean cooking() {
    var notes = me.person.notes;
    return (
      notes.ready > 0 &&
      Make.known(me, notes.furnace, Blocks.FURNACE, FAR) != null
    );
  }

  boolean canSleep() {
    return bag.has(BED) || Sleep.bed(me) != null;
  }

  long night() {
    return me.level().getDayTime() / 24000;
  }

  /** Someone real, that is. Friends don't wait for each other */
  static boolean someoneSleeps(Body me) {
    for (ServerPlayer player : me.serverLevel().players()) {
      if (!(player instanceof Body) && player.isSleeping()) return true;
    }
    return false;
  }

  static final Predicate<ItemStack> BED = stack -> stack.is(ItemTags.BEDS);

  /** What they put down somewhere and dig up again to take it along */
  private static boolean furniture(ItemStack stack) {
    return (
      BED.test(stack) ||
      stack.is(Items.CRAFTING_TABLE) ||
      stack.is(Items.FURNACE)
    );
  }

  @Nullable
  private Job tools() {
    int level = pickaxe();
    int stone = bag.count(ItemTags.STONE_TOOL_MATERIALS);
    if (level < 0) {
      if (stone >= 3 && Recipes.can(me, Items.STONE_PICKAXE)) {
        return Make.one(me, Items.STONE_PICKAXE);
      }
      if (wood() >= 9 || Recipes.can(me, Items.WOODEN_PICKAXE)) {
        return Make.one(me, Items.WOODEN_PICKAXE);
      }
      return chop(3 + random.nextInt(4));
    }
    if (level == 0) {
      if (stone < 9 + random.nextInt(8)) return stone(12 + random.nextInt(9));
      return Recipes.can(me, Items.STONE_PICKAXE) ? stoneTools() : wooden();
    }
    if (!bag.has(stack -> stack.is(ItemTags.AXES)) && stone >= 3) {
      return Recipes.can(me, Items.STONE_AXE) ? stoneTools() : wooden();
    }
    return null;
  }

  /** Has everything for a new pickaxe */
  private boolean canPick() {
    return (
      Recipes.can(me, Items.STONE_PICKAXE) ||
      Recipes.can(me, Items.WOODEN_PICKAXE)
    );
  }

  /** Can wait until morning if they don't dare to go out there now */
  @Nullable
  private Job wooden() {
    return below() && waits() ? null : chop(4 + random.nextInt(4));
  }

  /** There are no trees in a mine */
  private Job chop(int count) {
    return below() ? up() : new Chop(count);
  }

  private Job stoneTools() {
    int more = pickaxe() < 1 ? bag.count(Items.STONE_PICKAXE) + 1 : 1;
    return new Make(
      List.of(
        new Make.Wish(Items.STONE_PICKAXE, more),
        new Make.Wish(Items.STONE_AXE, 1),
        new Make.Wish(Items.STONE_SWORD, 1)
      )
    );
  }

  /** Under the dirt there's always stone */
  private Job stone(int count) {
    return new Mine(
      it -> it.bag.count(ItemTags.STONE_TOOL_MATERIALS) >= count,
      me.getBlockY() - (below() ? 1 : 7 + random.nextInt(5)),
      dark(me)
    );
  }

  /** Wood for the night, the next trees are far away down there */
  @Nullable
  private Job evening() {
    long time = me.level().getDayTime() % 24000;
    boolean late = time > 10500 && !dark(me);
    if (!late || canSleep() || below() || !treeWithin(40)) return null;
    return wood() < 12 ? new Chop(3 + random.nextInt(3)) : null;
  }

  private boolean treeWithin(double far) {
    BlockPos tree = me.eyes().tree();
    return tree != null && tree.closerToCenterThan(me.position(), far);
  }

  /** Meat, and wool as long as there's no bed */
  @Nullable
  private Job animals() {
    boolean hungry = bag.count(stack -> Food.any(me, stack)) < 3;
    boolean tired = !canSleep() && !Hunt.enoughWool(me);
    if (!hungry && !tired) return null;
    long now = me.level().getGameTime();
    boolean searches = now >= searchAgain;
    if (below()) return searches ? up() : null;
    Hunt wool = Hunt.wool();
    if (tired && Hunt.around(me, wool)) return found(wool);
    Hunt meat = Hunt.food(3 + random.nextInt(4));
    if (hungry && Hunt.around(me, meat)) return found(meat);
    if (!searches) return null;
    // Nobody looks for sheep all day long
    if (++searched > (hungry ? 2 : 1)) {
      searched = 0;
      boolean starving = hungry && me.getFoodData().getFoodLevel() < 8;
      searchAgain = now + (starving ? 1000 : 6000) + random.nextInt(4000);
      return null;
    }
    return new Explore(
      it ->
        (hungry && Hunt.around(it, meat)) || (tired && Hunt.around(it, wool))
    );
  }

  private Job found(Hunt hunt) {
    searched = 0;
    return hunt;
  }

  @Nullable
  private Job cook(int least) {
    int raw = bag.count(stack -> Food.raw(me, stack));
    if (raw < least) return null;
    return furnace(stack -> Food.raw(me, stack), Math.min(raw, 6));
  }

  /** Something to melt, and a furnace first if there's none */
  @Nullable
  private Job furnace(Predicate<ItemStack> what, int count) {
    if (cooking() || !bag.has(Cook::fuels)) return null;
    BlockPos known = me.person.notes.furnace;
    if (
      bag.count(Items.FURNACE) > 0 ||
      Make.known(me, known, Blocks.FURNACE, 24) != null
    ) {
      return Cook.start(what, count);
    }
    return Recipes.can(me, Items.FURNACE)
      ? Make.one(me, Items.FURNACE)
      : null;
  }

  /** Out of the ground */
  private Job up() {
    // Nobody waits in there until they're frozen, or all night long
    boolean cold = me.isInPowderSnow;
    if (waits() && !cold && ++waited % 8 > 0) {
      return new Rest(100 + random.nextInt(300));
    }
    return new Once(Do.digTo(Goal.outside(me.terrain)));
  }

  /** A bed, torches and iron, whatever's possible right now */
  @Nullable
  private Job comfort() {
    if (bag.count(Items.TORCH) < 6 && Mine.moreTorches(me)) {
      return torches();
    }
    if (!bag.has(BED) && Sleep.bed(me) == null) {
      for (ItemStack stack : me.getInventory().items) {
        if (!stack.is(ItemTags.WOOL)) continue;
        if (bag.count(stack.getItem()) < 3) continue;
        Item bed = Beds.of(stack);
        if (bed != null && Recipes.can(me, bed)) return Make.one(me, bed);
      }
    }
    int raw = bag.count(Tags.Items.RAW_MATERIALS_IRON);
    if (raw >= 3) {
      Job melt = furnace(
        stack -> stack.is(Tags.Items.RAW_MATERIALS_IRON),
        Math.min(raw, 8)
      );
      if (melt != null) return melt;
    }
    for (Item item : IRON_THINGS) {
      if (bag.count(item) > 0 || worn(item)) continue;
      if (Recipes.can(me, item)) return Make.one(me, item);
    }
    return null;
  }

  private static Job torches() {
    return new Make(List.of(new Make.Wish(Items.TORCH, 16)));
  }

  /** Down for iron, or up again once there's no reason to be there */
  private Job deeper() {
    boolean below = below();
    if (dark(me)) {
      // The next pickaxe needs some as well
      boolean more = wood() < 8 && !below && !scared() && treeWithin(20);
      if (more) return new Chop(3);
      return new Mine(it -> !dark(it), 30, !below);
    }
    if (wood() < 12 && !below) return new Chop(5 + random.nextInt(5));
    int iron =
      bag.count(Tags.Items.RAW_MATERIALS_IRON) + bag.count(Items.IRON_INGOT);
    boolean hungry = bag.count(stack -> Food.any(me, stack)) == 0;
    if (iron < 12 && !(hungry && below)) {
      int more = iron + 4 + random.nextInt(8);
      return new Mine(
        it -> it.bag.count(Tags.Items.RAW_MATERIALS_IRON) >= more,
        16 + random.nextInt(25),
        false
      );
    }
    if (pickaxe() >= 2 && !hungry && bag.count(Items.DIAMOND) < 5) {
      int more = bag.count(Items.DIAMOND) + 1 + random.nextInt(3);
      return new Mine(
        it -> it.bag.count(Items.DIAMOND) >= more,
        -58 + random.nextInt(6),
        false
      );
    }
    if (below) return up();
    ServerPlayer friend = someone(120);
    if (friend != null && random.nextInt(3) == 0) return new Visit(friend);
    return new Explore(it -> false);
  }

  static boolean dark(Body me) {
    if (me.level().dimension() != Level.OVERWORLD) return false;
    long time = me.level().getDayTime() % 24000;
    return time > 12600 && time < 23300;
  }

  private boolean below() {
    return Spots.below(me);
  }

  /** In planks */
  private int wood() {
    return bag.count(ItemTags.PLANKS) + 4 * bag.count(ItemTags.LOGS);
  }

  /** -1 without one, 0 for wood and gold, then stone, iron and so on */
  private int pickaxe() {
    int best = -1;
    for (ItemStack stack : me.getInventory().items) {
      if (!Mine.PICKAXE.test(stack)) continue;
      // One that's about to break doesn't count
      if (stack.getMaxDamage() - stack.getDamageValue() < 8) continue;
      int level = 1;
      if (stack.getItem() instanceof TieredItem item) {
        level = switch (item.getTier()) {
          case Tiers.WOOD, Tiers.GOLD -> 0;
          case Tiers.STONE -> 1;
          case Tiers.IRON -> 2;
          default -> 3;
        };
      }
      best = Math.max(best, level);
    }
    return best;
  }

  @Nullable
  private ServerPlayer someone(double far) {
    for (ServerPlayer player : me.serverLevel().players()) {
      if (player instanceof Body || player.isSpectator()) continue;
      if (!player.isAlive() || player.getAbilities().flying) continue;
      if (player.closerThan(me, far)) return player;
    }
    return null;
  }

  private boolean worn(Item item) {
    for (ItemStack stack : me.getInventory().armor) {
      if (stack.is(item)) return true;
    }
    return me.getOffhandItem().is(item);
  }

  /** The slot with armor for a place where they wear nothing yet, or -1 */
  private int better() {
    var items = me.getInventory().items;
    for (int i = 0; i < items.size(); i++) {
      if (items.get(i).is(Items.SHIELD) && me.getOffhandItem().isEmpty()) {
        return i;
      }
      if (!(items.get(i).getItem() instanceof ArmorItem armor)) continue;
      EquipmentSlot slot = armor.getEquipmentSlot();
      // Horses and wolves have armor as well
      if (!me.canUseSlot(slot)) continue;
      if (me.getItemBySlot(slot).isEmpty()) return i;
    }
    return -1;
  }

  private Act.Result dress(Body me) {
    int slot = better();
    if (slot < 0) return Act.Result.DONE;
    me.screen(8 + random.nextInt(8));
    ItemStack stack = me.getInventory().getItem(slot);
    int from = slot < 9 ? slot + 36 : slot;
    // Button 40 is the other hand
    if (stack.is(Items.SHIELD)) {
      me.inventoryMenu.clicked(from, 40, ClickType.SWAP, me);
    } else {
      me.inventoryMenu.clicked(from, 0, ClickType.QUICK_MOVE, me);
    }
    return Act.Result.GOING;
  }
}
