package com.nexolith.leftthegame.fake;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Gets them somewhere the way you would: straight lines, sprinting and jumping */
public final class Walk {

  private final FakePlayer me;
  /** Minecraft only finds ways for mobs, so this one gets asked. It's never in the world */
  private final Zombie guide;
  private Path path;
  private Vec3 goal = Vec3.ZERO;
  private Vec3 last = Vec3.ZERO;
  private BlockPos door;
  private boolean hops;
  private int drop, age, time, stuck, wait;
  /** How often in a row they didn't get there */
  int failed;

  Walk(FakePlayer me) {
    this.me = me;
    guide = new Zombie(me.level()) {
      @Override
      public boolean isInWater() {
        return me.isInWater();
      }

      @Override
      public int getMaxFallDistance() {
        return drop;
      }
    };
    guide.setOnGround(true);
    guide.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(64);
    // They break leaves that are in the way, but only if there's no way around
    guide.setPathfindingMalus(PathType.LEAVES, 6);
    var navigation = (GroundPathNavigation) guide.getNavigation();
    navigation.setCanFloat(true);
    navigation.setCanOpenDoors(true);
    navigation.setMaxVisitedNodesMultiplier(4);
  }

  /** One step closer. False when they're there, or when there's no way */
  public boolean to(Vec3 spot, double near) {
    boolean moved = !spot.closerThan(goal, 1);
    if (moved) stuck = time = wait = 0;
    if (me.position().closerThan(spot, near)) {
      path = null;
      failed = 0;
      return false;
    }
    if (me.tickCount < wait) return false;
    if (path == null || path.isDone() || ++age > 100 || (moved && age > 10)) {
      if (!me.onGround() && !me.isInWater()) return true;
      // They only jump down somewhere high if there's no other way
      if (!find(spot, near, 3) && !find(spot, near, 8)) return fail();
    }
    if (me.tickCount % 20 == 0) {
      boolean still = me.position().subtract(last).horizontalDistance() < 0.7;
      stuck = still ? stuck + 1 : 0;
      if (still) age += 50;
      last = me.position();
    }
    if (stuck > 4 || ++time > 500) return fail();
    step();
    return true;
  }

  private boolean fail() {
    path = null;
    stuck = time = 0;
    wait = me.tickCount + 20;
    failed++;
    return false;
  }

  /** Everything around here they'd like to have */
  List<ItemEntity> items() {
    return me
      .level()
      .getEntitiesOfClass(
        ItemEntity.class,
        me.getBoundingBox().inflate(8),
        item ->
          me.wants(item) &&
          item.getAge() < 900 &&
          !item.getTags().contains("lost")
      );
  }

  /** Picks it up. False once it's all gone */
  public boolean loot() {
    var items = items();
    if (items.isEmpty()) return false;
    ItemEntity item = Collections.min(
      items,
      Comparator.comparingDouble(me::distanceToSqr)
    );
    if (!to(item.position(), 0.6) && failed > 0) {
      // Can't get to that one
      item.addTag("lost");
      failed = 0;
    }
    return true;
  }

  /** Looks 64 blocks far. If that's not enough they go as far as they can and look again */
  private boolean find(Vec3 spot, double near, int drop) {
    this.drop = drop;
    guide.setPos(me.position());
    path = guide
      .getNavigation()
      .createPath(Set.of(BlockPos.containing(spot)), (int) near);
    goal = spot;
    age = 0;
    hops = me.getRandom().nextBoolean();
    if (path == null || path.getNodeCount() == 0) return false;
    double left = node(path.getNodeCount() - 1).distanceTo(spot);
    return path.canReach() || left < me.position().distanceTo(spot) - 2;
  }

  private void step() {
    Vec3 at = me.position();
    int next = path.getNextNodeIndex();
    boolean more = next + 1 < path.getNodeCount();
    Vec3 to = node(next);
    boolean there =
      to.subtract(at).horizontalDistance() < 0.4 && Math.abs(to.y - at.y) < 1;
    if (there || (more && straight(at, node(next + 1)))) {
      path.advance();
      if (path.isDone()) return;
      to = node(next + 1);
    }
    if (blocked(path.getNextNodePos())) return;

    Vec3 way = to.subtract(at);
    double far = way.horizontalDistance();
    float off =
      (float) Mth.atan2(-way.x, way.z) - me.getYRot() * Mth.DEG_TO_RAD;
    me.zza = Mth.cos(off);
    me.xxa = -Mth.sin(off);
    boolean run = me.zza > 0.7 && !me.isInWater() && at.distanceTo(goal) > 2.5;
    if (run != me.isSprinting()) me.setSprinting(run);
    boolean up = way.y > 0.6 && far < 1.6;
    boolean bump = stuck > 0 && me.horizontalCollision;
    me.setJumping(up || bump || me.isInWater() || (run && hops && far > 5));
    // Eyes on the ground a bit further ahead
    int ahead = path.getNextNodeIndex() + (far < 3 ? 2 : 0);
    me.eyes.at(node(Math.min(ahead, path.getNodeCount() - 1)).add(0, 1.1, 0));
  }

  /** Opens the door, or breaks the leaves */
  private boolean blocked(BlockPos feet) {
    BlockPos at = me.blockPosition();
    if (feet.distManhattan(at) > 3) return false;
    // On a diagonal the two next to it are in the way too
    for (BlockPos pos : List.of(
      feet,
      new BlockPos(at.getX(), feet.getY(), feet.getZ()),
      new BlockPos(feet.getX(), feet.getY(), at.getZ())
    )) {
      for (BlockPos part : List.of(pos.above(), pos)) {
        BlockState state = me.level().getBlockState(part);
        if (state.is(BlockTags.LEAVES)) return (
          Land.natural(me.serverLevel(), part) && me.hands.mine(part)
        );
      }
    }
    BlockState state = me.level().getBlockState(feet);
    if (state.getBlock() instanceof DoorBlock block && !block.isOpen(state)) {
      block.setOpen(me, me.level(), state, feet, true);
      me.swing(InteractionHand.MAIN_HAND);
      door = feet;
    }
    return false;
  }

  /** Nobody leaves the door open */
  void tick() {
    if (door == null || door.closerToCenterThan(me.position(), 2)) return;
    BlockState state = me.level().getBlockState(door);
    if (state.getBlock() instanceof DoorBlock block) block.setOpen(
      me,
      me.level(),
      state,
      door,
      false
    );
    door = null;
  }

  /** The middle of that block, on top of what's there */
  private Vec3 node(int i) {
    BlockPos pos = path.getNodePos(i);
    boolean water = me.level().getFluidState(pos).is(FluidTags.WATER);
    double y = water
      ? pos.getY() + 0.5
      : WalkNodeEvaluator.getFloorLevel(me.level(), pos);
    return new Vec3(pos.getX() + 0.5, y, pos.getZ() + 0.5);
  }

  /** Could they just run there? */
  private boolean straight(Vec3 from, Vec3 to) {
    if (Math.abs(to.y - from.y) > 0.1) return false;
    double steps = Math.ceil(to.distanceTo(from) * 2);
    for (int i = 0; i <= steps; i++) {
      Vec3 at = from.lerp(to, i / steps);
      AABB body = me
        .getDimensions(Pose.STANDING)
        .makeBoundingBox(at)
        .inflate(0.1, 0, 0.1);
      var type = WalkNodeEvaluator.getPathTypeStatic(
        guide,
        BlockPos.containing(at)
      );
      if (
        type != PathType.WALKABLE || !me.level().noCollision(me, body)
      ) return false;
    }
    return true;
  }
}
