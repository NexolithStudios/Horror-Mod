package com.nexolith.leftthegame.fake.way;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** What a block means to someone on foot. Top is how high its floor is. */
public record Ground(Kind kind, float top) {
  public enum Kind {
    OPEN,
    WATER,
    LADDER,
    DOOR,
    /** Slabs, snow, carpets, paths: feet end up inside the block */
    LOW,
    FULL,
    /** Fences, chests and everything else nobody walks over */
    WALL,
    /** Hurts or takes you somewhere else */
    BAD,
  }

  static final Ground UNKNOWN = new Ground(Kind.BAD, 1);
  static final Ground AIR = new Ground(Kind.OPEN, 0);

  private static final Map<BlockState, Ground> KNOWN =
    new Reference2ObjectOpenHashMap<>();

  public static Ground of(BlockState state) {
    return state.isAir() ? AIR : KNOWN.computeIfAbsent(state, Ground::read);
  }

  /** A body fits through here */
  public boolean open() {
    return switch (kind) {
      case OPEN, WATER, LADDER, DOOR -> true;
      default -> false;
    };
  }

  public boolean is(Kind kind) {
    return this.kind == kind;
  }

  private static Ground read(BlockState state) {
    Block block = state.getBlock();
    var fluid = state.getFluidState();
    if (hurts(state) || fluid.is(FluidTags.LAVA)) return UNKNOWN;
    if (block instanceof DoorBlock) {
      boolean wood = DoorBlock.isWoodenDoor(state);
      return new Ground(wood ? Kind.DOOR : Kind.WALL, 1);
    }
    if (block instanceof FenceGateBlock) return new Ground(Kind.DOOR, 1);
    var shape = state.getCollisionShape(
      EmptyBlockGetter.INSTANCE,
      BlockPos.ZERO
    );
    if (state.hasBlockEntity() || block.hasDynamicShape()) {
      return new Ground(shape.isEmpty() ? Kind.OPEN : Kind.WALL, 1);
    }
    if (shape.isEmpty()) {
      if (fluid.is(FluidTags.WATER)) return new Ground(Kind.WATER, 0);
      if (state.is(BlockTags.CLIMBABLE)) return new Ground(Kind.LADDER, 0);
      return AIR;
    }
    if (state.is(BlockTags.CLIMBABLE)) return new Ground(Kind.LADDER, 0);
    AABB box = shape.bounds();
    boolean wide =
      box.minX < 0.2 && box.maxX > 0.8 && box.minZ < 0.2 && box.maxZ > 0.8;
    float top = (float) shape.max(Axis.Y);
    if (!wide || box.minY > 0 || top > 1.01F) return new Ground(Kind.WALL, 1);
    if (top > 0.99F) return new Ground(Kind.FULL, 1);
    return new Ground(fluid.isEmpty() ? Kind.LOW : Kind.WALL, top);
  }

  private static boolean hurts(BlockState state) {
    // These pull people down to the magma at the bottom
    if (state.is(Blocks.BUBBLE_COLUMN)) {
      return state.getValue(BubbleColumnBlock.DRAG_DOWN);
    }
    return (
      state.is(BlockTags.FIRE) ||
      state.is(BlockTags.PORTALS) ||
      state.is(Blocks.CACTUS) ||
      state.is(Blocks.MAGMA_BLOCK) ||
      state.is(Blocks.SWEET_BERRY_BUSH) ||
      state.is(Blocks.WITHER_ROSE) ||
      state.is(Blocks.COBWEB) ||
      state.is(Blocks.POWDER_SNOW) ||
      state.is(Blocks.LAVA_CAULDRON) ||
      state.is(Blocks.POINTED_DRIPSTONE) ||
      state.is(Blocks.TRIPWIRE) ||
      state.is(Blocks.SCULK_SHRIEKER) ||
      CampfireBlock.isLitCampfire(state)
    );
  }
}
