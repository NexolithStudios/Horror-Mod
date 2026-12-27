package com.nexolith.leftthegame.fake.body;

import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.fake.way.Finder;
import com.nexolith.leftthegame.memory.Built;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

/** Both mouse buttons. Nothing works through walls or behind their back. */
public final class Hands {

  public enum Work {
    BUSY,
    DONE,
    /** No way to get at it from here */
    STUCK,
  }

  /** Blocks that friends dig through when they're in the way */
  public static final TagKey<Block> NATURAL = TagKey.create(
    Registries.BLOCK,
    LeftTheGame.id("natural")
  );

  private final Body body;
  private final RandomSource random;

  /** What someone wants gone this tick */
  @Nullable
  private BlockPos wanted;
  @Nullable
  private BlockPos digging;
  private Direction side = Direction.UP;
  private float done;
  private int pause;
  /** They can't get out anywhere, so they dig even where you live */
  public boolean stuck;

  /** A leaf in front of what they really want, so that one goes first */
  @Nullable
  private BlockPos leaf;
  @Nullable
  private BlockPos behind;

  @Nullable
  private BlockPos aimedAt;
  @Nullable
  private Vec3 aim;
  /** Ticks they looked there already and still missed it */
  private int missed;

  Hands(Body body) {
    this.body = body;
    random = body.getRandom();
  }

  void tick() {
    if (digging != null && !digging.equals(wanted)) stop();
    wanted = null;
    if (pause > 0) pause--;
  }

  /** In the middle of a block, and it's whole again if they stop */
  public boolean digs() {
    return digging != null;
  }

  /** Holds the left button as long as it's called every tick */
  public Work dig(BlockPos pos) {
    BlockState state = body.terrain.state(pos);
    if (state == null) return Work.STUCK;
    if (state.isAir() || state.getBlock() instanceof LiquidBlock) {
      return Work.DONE;
    }
    if (pos.equals(digging)) return keepDigging(pos, state);
    // Swimmers bob up and down, and see another leaf in front of it each time
    boolean started = digging != null && digging.equals(leaf);
    if (started && pos.equals(behind)) return clear(digging);
    BlockHitResult hit = crosshair();
    if (hit == null || !hit.getBlockPos().equals(pos)) {
      Vec3 spot = spot(pos);
      if (spot != null) {
        point(spot, 2.5F);
        return Work.BUSY;
      }
      leaf = cover(pos);
      if (leaf == null) return mows() ? Work.BUSY : Work.STUCK;
      behind = pos.immutable();
      return clear(leaf);
    }
    wanted = pos.immutable();
    if (!body.bag.hold(body.bag.toolFor(state))) return Work.BUSY;
    if (pause > 0) {
      // The button stays down between two blocks
      body.swing(InteractionHand.MAIN_HAND);
      return Work.BUSY;
    }
    if (digging != null) stop();
    side = hit.getDirection();
    act(pos, Action.START_DESTROY_BLOCK);
    body.swing(InteractionHand.MAIN_HAND);
    if (body.level().getBlockState(pos).isAir()) {
      pause = 1 + random.nextInt(4);
      return Work.DONE;
    }
    digging = pos.immutable();
    done = 0;
    return Work.BUSY;
  }

  /** High grass right in their face, they only click on that until it's gone */
  private boolean mows() {
    BlockHitResult hit = crosshair();
    return hit != null && hit.isInside() && mow(hit);
  }

  /** One click is enough for grass and flowers, but nobody's wheat */
  private boolean mow(BlockHitResult hit) {
    BlockPos pos = hit.getBlockPos();
    BlockState state = body.level().getBlockState(pos);
    if (state.getDestroySpeed(body.level(), pos) != 0) return false;
    boolean flower = state.is(BlockTags.FLOWERS);
    boolean wild =
      state.canBeReplaced() ||
      (flower && !Built.near(body.serverLevel(), pos));
    if (!wild || pause > 0) return wild;
    stop();
    side = hit.getDirection();
    act(pos, Action.START_DESTROY_BLOCK);
    body.swing(InteractionHand.MAIN_HAND);
    pause = 2 + random.nextInt(4);
    return true;
  }

  /** Something in the way, what they want comes after it */
  private Work clear(BlockPos pos) {
    return dig(pos) == Work.STUCK ? Work.STUCK : Work.BUSY;
  }

  private Work keepDigging(BlockPos pos, BlockState state) {
    // Something pushed them away from it
    if (!body.canInteractWithBlock(pos, 0)) {
      stop();
      return Work.BUSY;
    }
    wanted = digging;
    body.mouse.at(aimedAt != null && aimedAt.equals(pos) && aim != null
      ? aim
      : Vec3.atCenterOf(pos), 6);
    body.swing(InteractionHand.MAIN_HAND);
    done += state.getDestroyProgress(body, body.level(), pos);
    if (done < 1) return Work.BUSY;
    act(pos, Action.STOP_DESTROY_BLOCK);
    digging = null;
    // The game itself waits five ticks, people a bit longer now and then
    pause = 5 + (random.nextInt(5) == 0 ? random.nextInt(8) : 0);
    return body.level().getBlockState(pos).isAir() ? Work.DONE : Work.BUSY;
  }

  private void stop() {
    if (digging == null) return;
    act(digging, Action.ABORT_DESTROY_BLOCK);
    body.resetAttackStrengthTicker();
    digging = null;
  }

  private void act(BlockPos pos, Action action) {
    int top = body.level().getMaxBuildHeight();
    body.gameMode.handleBlockBreakAction(pos, action, side, top, 0);
  }

  /** One right click on a block, true once it happened */
  public boolean use(BlockPos pos) {
    BlockHitResult hit = crosshair();
    if (hit == null || !hit.getBlockPos().equals(pos)) {
      Vec3 spot = spot(pos);
      BlockPos cover = spot == null ? cover(pos) : null;
      if (cover != null) {
        dig(cover);
      } else if (spot != null || !mows()) {
        point(spot != null ? spot : Vec3.atCenterOf(pos), 3);
      }
      return false;
    }
    body.mouse.turn(body.getYRot(), body.getXRot(), 5);
    if (pause > 0) return false;
    click(hit);
    return true;
  }

  /** Puts a block from the bag there, against whatever is next to it */
  public Work place(BlockPos pos, Predicate<ItemStack> what) {
    BlockState there = body.terrain.state(pos);
    if (there == null) return Work.STUCK;
    if (!there.canBeReplaced()) return Work.DONE;
    if (body.bag.find(what) < 0) return Work.STUCK;
    if (!body.bag.hold(what)) return Work.BUSY;
    if (solid(body.getMainHandItem()) && blocked(pos)) return Work.STUCK;
    BlockHitResult hit = crosshair();
    if (hit == null || !lands(hit, pos)) {
      Vec3 spot = against(pos);
      if (spot == null) return mows() ? Work.BUSY : Work.STUCK;
      point(spot, 2);
      return Work.BUSY;
    }
    body.mouse.turn(body.getYRot(), body.getXRot(), 5);
    if (pause > 0) return Work.BUSY;
    return click(hit).consumesAction() ? Work.DONE : Work.STUCK;
  }

  /** More exact each time the crosshair ends up right next to it */
  private void point(Vec3 spot, float slack) {
    if (body.mouse.settled()) missed++;
    body.mouse.at(spot, Math.max(0.1F, slack - 0.5F * missed));
  }

  private void aimAt(BlockPos pos, Vec3 spot) {
    if (!pos.equals(aimedAt)) missed = 0;
    aimedAt = pos.immutable();
    aim = spot;
  }

  private boolean lands(BlockHitResult hit, BlockPos pos) {
    BlockPos at = hit.getBlockPos();
    BlockState state = body.level().getBlockState(at);
    if (state.canBeReplaced()) return at.equals(pos);
    return at.relative(hit.getDirection()).equals(pos) && !opens(at, state);
  }

  /** Torches fit anywhere, even where someone stands */
  private static boolean solid(ItemStack stack) {
    return (
      stack.getItem() instanceof BlockItem item &&
      !item
        .getBlock()
        .defaultBlockState()
        .getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
        .isEmpty()
    );
  }

  /** Someone stands where the block should go */
  public boolean blocked(BlockPos pos) {
    return !body
      .level()
      .isUnobstructed(null, Shapes.create(new AABB(pos)));
  }

  private InteractionResult click(BlockHitResult hit) {
    InteractionResult result = body.gameMode.useItemOn(
      body,
      body.level(),
      body.getMainHandItem(),
      InteractionHand.MAIN_HAND,
      hit
    );
    // The server leaves the arm to the game that clicked
    if (result.consumesAction() && !body.isUsingItem()) {
      body.swing(InteractionHand.MAIN_HAND);
    }
    pause = 5 + random.nextInt(5);
    return result;
  }

  /** Starts eating, drinking or drawing what's in the hand and holds on */
  public void useItem() {
    if (body.isUsingItem() || pause > 0) return;
    body.gameMode.useItem(
      body,
      body.level(),
      body.getMainHandItem(),
      InteractionHand.MAIN_HAND
    );
    pause = 5;
  }

  /**
   * Swings at someone once it counts, true if it could reach them. High grass
   * in between goes as soon as they see it.
   */
  public boolean hit(Entity target, boolean counts) {
    if (pause > 0 || body.isUsingItem()) return false;
    if (!body.canInteractWithEntity(target, 0)) return false;
    if (!aimedAt(target) || !counts) return false;
    body.attack(target);
    body.swing(InteractionHand.MAIN_HAND);
    pause = 2 + random.nextInt(3);
    return true;
  }

  private boolean aimedAt(Entity target) {
    Vec3 eye = body.getEyePosition();
    Vec3 far = eye.add(view().scale(body.entityInteractionRange()));
    AABB box = target.getBoundingBox().inflate(target.getPickRadius());
    if (box.contains(eye)) return true;
    var hit = box.clip(eye, far);
    if (hit.isEmpty()) return false;
    BlockHitResult wall = crosshair();
    if (wall == null) return true;
    double near = wall.getLocation().distanceToSqr(eye);
    if (near > hit.get().distanceToSqr(eye)) return true;
    // High grass in between, so this click only gets rid of that
    mow(wall);
    return false;
  }

  private Vec3 view() {
    return Vec3.directionFromRotation(body.getXRot(), body.getYRot());
  }

  /** The block they'd hit right now */
  @Nullable
  public BlockHitResult crosshair() {
    Vec3 eye = body.getEyePosition();
    Vec3 far = eye.add(view().scale(body.blockInteractionRange()));
    BlockHitResult hit = look(eye, far);
    return hit.getType() == HitResult.Type.BLOCK ? hit : null;
  }

  private BlockHitResult look(Vec3 from, Vec3 to) {
    return body
      .level()
      .clip(
        new ClipContext(
          from,
          to,
          ClipContext.Block.OUTLINE,
          ClipContext.Fluid.NONE,
          body
        )
      );
  }

  /** Leaves, grass or a torch in front of it, those can go first */
  @Nullable
  private BlockPos cover(BlockPos pos) {
    BlockPos front = front(pos);
    if (front == null || front.equals(pos)) return null;
    BlockState state = body.terrain.state(front);
    if (state == null || !(torch(front, state) || may(front, state))) {
      return null;
    }
    return state.getDestroySpeed(body.level(), front) > 0.6F ? null : front;
  }

  /** One of their own, it lights the way they came */
  private boolean torch(BlockPos pos, BlockState state) {
    boolean torch = state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH);
    return torch && !Built.near(body.serverLevel(), pos);
  }

  /** What's in front of this block */
  @Nullable
  private BlockPos front(BlockPos pos) {
    Vec3 eye = body.getEyePosition();
    Vec3 center = Vec3.atCenterOf(pos);
    double far = eye.distanceTo(center);
    if (far > body.blockInteractionRange() + 0.4) return null;
    BlockHitResult hit = look(eye, center);
    return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
  }

  public boolean sees(BlockPos pos) {
    return spot(pos) != null;
  }

  /** Close enough, with nothing but leaves in between */
  public boolean reaches(BlockPos pos) {
    return sees(pos) || cover(pos) != null;
  }

  /** A point on this block in sight and in reach, not always the middle */
  @Nullable
  private Vec3 spot(BlockPos pos) {
    if (pos.equals(aimedAt) && aim != null && hits(aim, pos)) return aim;
    AABB box = body
      .level()
      .getBlockState(pos)
      .getShape(body.level(), pos)
      .move(pos.getX(), pos.getY(), pos.getZ())
      .toAabbs()
      .stream()
      .reduce(AABB::minmax)
      .orElse(new AABB(pos));
    Vec3 best = null;
    double close = Double.MAX_VALUE;
    Vec3 eye = body.getEyePosition();
    for (int i = 0; i < 7; i++) {
      Vec3 point = box.getCenter();
      if (i > 0) {
        Direction face = Direction.values()[i - 1];
        double x = 0.2 + 0.6 * random.nextDouble();
        double y = 0.2 + 0.6 * random.nextDouble();
        double z = 0.2 + 0.6 * random.nextDouble();
        if (face.getStepX() != 0) x = face.getStepX() > 0 ? 0.98 : 0.02;
        if (face.getStepY() != 0) y = face.getStepY() > 0 ? 0.98 : 0.02;
        if (face.getStepZ() != 0) z = face.getStepZ() > 0 ? 0.98 : 0.02;
        point = new Vec3(
          box.minX + box.getXsize() * x,
          box.minY + box.getYsize() * y,
          box.minZ + box.getZsize() * z
        );
      }
      double far = point.distanceToSqr(eye);
      if (far >= close || !hits(point, pos)) continue;
      best = point;
      close = far;
    }
    if (best != null) aimAt(pos, best);
    return best;
  }

  private boolean hits(Vec3 point, BlockPos pos) {
    BlockHitResult hit = towards(point);
    return hit != null && hit.getBlockPos().equals(pos);
  }

  /** What they'd click if they looked exactly there */
  @Nullable
  private BlockHitResult towards(Vec3 point) {
    Vec3 eye = body.getEyePosition();
    Vec3 way = point.subtract(eye);
    double far = way.length();
    if (far > body.blockInteractionRange() - 0.1) return null;
    // A little further, so it doesn't end right on the surface
    BlockHitResult hit = look(eye, eye.add(way.scale((far + 0.1) / far)));
    return hit.getType() == HitResult.Type.BLOCK ? hit : null;
  }

  /** There's something in sight to put a block against */
  public boolean puts(BlockPos pos) {
    return against(pos) != null;
  }

  /** A point on a neighbor's face that a new block would stick to */
  @Nullable
  private Vec3 against(BlockPos pos) {
    if (pos.equals(aimedAt) && aim != null && sticks(aim, pos)) return aim;
    Vec3 eye = body.getEyePosition();
    Vec3 best = null;
    double most = 0;
    for (Direction face : Direction.values()) {
      BlockPos next = pos.relative(face);
      BlockState state = body.terrain.state(next);
      if (state == null || state.canBeReplaced()) continue;
      // Nothing we carry sticks to a ceiling
      if (face == Direction.UP && !solid(body.getMainHandItem())) continue;
      Vec3 out = Vec3.atLowerCornerOf(face.getNormal());
      for (int i = 0; i < 3; i++) {
        Vec3 point = Vec3.atCenterOf(pos).add(
          face.getStepX() * 0.5 + spread(face.getStepX()),
          face.getStepY() * 0.5 + spread(face.getStepY()),
          face.getStepZ() * 0.5 + spread(face.getStepZ())
        );
        // Straight on is the easiest to hit
        double facing = point.subtract(eye).normalize().dot(out);
        if (facing <= most || !sticks(point, pos)) continue;
        best = point;
        most = facing;
      }
    }
    if (best != null) aimAt(pos, best);
    return best;
  }

  private boolean sticks(Vec3 point, BlockPos pos) {
    BlockHitResult hit = towards(point);
    return hit != null && lands(hit, pos);
  }

  /** A click on these does something else */
  private boolean opens(BlockPos pos, BlockState state) {
    return (
      state.getMenuProvider(body.level(), pos) != null ||
      state.is(BlockTags.DOORS) ||
      state.is(BlockTags.TRAPDOORS) ||
      state.is(BlockTags.FENCE_GATES) ||
      state.is(BlockTags.BUTTONS) ||
      state.is(BlockTags.BEDS)
    );
  }

  private double spread(int step) {
    return step != 0 ? 0 : 0.6 * (random.nextDouble() - 0.5);
  }

  /** Only what nature put there, and nothing with lava behind it */
  public boolean may(BlockPos pos, BlockState state) {
    if (state.canBeReplaced() && state.getFluidState().isEmpty()) return true;
    if (!state.is(NATURAL) || touches(pos, FluidTags.LAVA)) return false;
    // Nobody builds with this one, and whoever stays in there freezes
    if (state.is(Blocks.POWDER_SNOW)) return true;
    return stuck || !Built.near(body.serverLevel(), pos);
  }

  /** Water or lava that would run in once this block is gone */
  public boolean touches(BlockPos pos, TagKey<Fluid> fluid) {
    for (Direction face : Direction.values()) {
      if (face == Direction.DOWN) continue;
      BlockState next = body.terrain.state(pos.relative(face));
      if (next == null || next.getFluidState().is(fluid)) return true;
    }
    return false;
  }

  /** Sand and gravel come down as soon as nothing holds them */
  public boolean falls(BlockPos pos) {
    BlockState state = body.terrain.state(pos);
    return state != null && state.getBlock() instanceof FallingBlock;
  }

  /** A stalactite, it would come down on somebody's head */
  private boolean hangs(BlockPos pos) {
    BlockState state = body.terrain.state(pos);
    return (
      state != null &&
      state.is(Blocks.POINTED_DRIPSTONE) &&
      state.getValue(PointedDripstoneBlock.TIP_DIRECTION) == Direction.DOWN
    );
  }

  /** For finding a way: how long it takes with the best tool they have */
  public float digTicks(int x, int y, int z, BlockState state) {
    BlockPos pos = new BlockPos(x, y, z);
    if (!may(pos, state)) return Finder.NO;
    float hard = state.getDestroySpeed(body.level(), pos);
    if (hard < 0 || hangs(pos.below())) return Finder.NO;
    if (hard == 0) return 3;
    // Nobody lets the water in, unless they're in there already
    boolean floods = !body.isInWater() && touches(pos, FluidTags.WATER);
    float trouble = floods ? 400 : 0;
    if (falls(pos.above())) trouble += 60;
    return 7 + trouble + body.bag.digTicks(state, hard);
  }
}
