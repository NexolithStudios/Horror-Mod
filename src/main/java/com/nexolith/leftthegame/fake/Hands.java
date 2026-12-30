package com.nexolith.leftthegame.fake;

import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Their mouse buttons. The game runs the same code for these as for your clicks */
public final class Hands {

  private final FakePlayer me;
  private BlockPos mining;
  private float done;
  private int rest;

  Hands(FakePlayer me) {
    this.me = me;
  }

  /** Keeps hitting it with the best tool. False once it's gone, or out of reach */
  public boolean mine(BlockPos pos) {
    BlockState state = me.level().getBlockState(pos);
    if (state.isAir() || !me.canInteractWithBlock(pos, 1)) {
      mining = null;
      return false;
    }
    if (!pos.equals(mining)) {
      stop();
      mining = pos.immutable();
      done = -1;
    }
    hold(
      item ->
        item.getDestroySpeed(state) +
        (item.isCorrectToolForDrops(state) ? 1 : 0)
    );
    me.eyes.at(Vec3.atCenterOf(pos));
    if (rest-- > 0 || !me.eyes.there()) return true;
    if (done < 0) {
      send(Action.START_DESTROY_BLOCK, pos);
      done = 0;
    }
    me.swing(InteractionHand.MAIN_HAND);
    done += state.getDestroyProgress(me, me.level(), pos);
    if (done >= 1) {
      send(Action.STOP_DESTROY_BLOCK, pos);
      mining = null;
      rest = 5;
    }
    return true;
  }

  public boolean busy() {
    return mining != null;
  }

  /** Lets go, or the cracks would stay */
  void stop() {
    if (mining != null && done >= 0) send(Action.ABORT_DESTROY_BLOCK, mining);
    mining = null;
    me.stopUsingItem();
  }

  private void send(Action action, BlockPos pos) {
    me.gameMode.handleBlockBreakAction(
      pos,
      action,
      Direction.UP,
      me.level().getMaxBuildHeight(),
      0
    );
  }

  /** Right clicks the top of the block below. True once they did */
  public boolean place(Item item, BlockPos pos) {
    boolean left = me.getOffhandItem().is(item);
    if (!left) hold(stack -> stack.is(item) ? 1 : 0);
    return click(
      pos.below(),
      left ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND
    );
  }

  public boolean click(BlockPos pos, InteractionHand hand) {
    Vec3 top = Vec3.atBottomCenterOf(pos.above());
    me.eyes.at(top);
    if (!me.eyes.there()) return false;
    var hit = new BlockHitResult(top, Direction.UP, pos, false);
    me.gameMode.useItemOn(me, me.level(), me.getItemInHand(hand), hand, hit);
    me.swing(hand);
    return true;
  }

  public void hit(LivingEntity enemy) {
    hold(Hands::damage);
    me.eyes.at(enemy.getEyePosition());
    if (
      !me.eyes.there() ||
      !me.canInteractWithEntity(enemy, 0) ||
      me.getAttackStrengthScale(0) < 1
    ) return;
    me.attack(enemy);
    me.swing(InteractionHand.MAIN_HAND);
  }

  /** False when they're full or have nothing */
  public boolean eat() {
    if (me.isUsingItem()) return true;
    if (!me.canEat(false)) return false;
    ItemStack food = hold(this::nutrition);
    if (nutrition(food) == 0) return false;
    me.gameMode.useItem(me, me.level(), food, InteractionHand.MAIN_HAND);
    return true;
  }

  /** Switches to the item they like best for this */
  public ItemStack hold(ToDoubleFunction<ItemStack> good) {
    Inventory bag = me.getInventory();
    int best = bag.selected;
    for (int i = 0; i < bag.items.size(); i++) {
      if (
        good.applyAsDouble(bag.items.get(i)) >
        good.applyAsDouble(bag.items.get(best))
      ) best = i;
    }
    if (best < 9) bag.selected = best;
    else bag.pickSlot(best);
    return me.getMainHandItem();
  }

  private static double damage(ItemStack stack) {
    if (stack.getItem() instanceof SwordItem) return 2 + stack.getMaxDamage();
    return stack.getItem() instanceof AxeItem ? 1 : 0;
  }

  /** Nothing with side effects, like rotten flesh */
  public double nutrition(ItemStack stack) {
    FoodProperties food = stack.getFoodProperties(me);
    return food == null || !food.effects().isEmpty() ? 0 : food.nutrition();
  }
}
