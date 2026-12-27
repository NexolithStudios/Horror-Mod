package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.memory.Built;
import com.nexolith.leftthegame.memory.Yours;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What someone noticed around them, nobody sees through walls */
public final class Eyes {

  /** Trees stand out, so people know them this many chunks away */
  private static final int FAR = 3;
  private static final int ACROSS = 2 * FAR + 1;

  private final Body me;
  private final Long2ObjectMap<List<BlockPos>> trees =
    new Long2ObjectOpenHashMap<>();
  /** Looked good, but there was no way to get there */
  private final LongSet hopeless = new LongOpenHashSet();
  private final IntSet unreachable = new IntOpenHashSet();
  private int turn;

  @Nullable
  private Mob danger;

  Eyes(Body me) {
    this.me = me;
  }

  void tick() {
    turn++;
    lookForTrees();
    if (turn % 4 == 0) danger = nearestMonster();
    if (turn % 6000 == 0) {
      hopeless.clear();
      unreachable.clear();
    }
  }

  /** One chunk each tick is plenty */
  private void lookForTrees() {
    ChunkPos here = me.chunkPosition();
    int i = turn % (ACROSS * ACROSS);
    int x = here.x + (i % ACROSS) - FAR;
    int z = here.z + i / ACROSS - FAR;
    long key = ChunkPos.asLong(x, z);
    LevelChunk chunk = me.serverLevel().getChunkSource().getChunkNow(x, z);
    if (chunk == null) {
      trees.remove(key);
      return;
    }
    List<BlockPos> found = new ArrayList<>();
    for (int j = 0; j < 256; j++) {
      int top = chunk.getHeight(
        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
        j & 15,
        j >> 4
      );
      BlockPos pos = chunk.getPos().getBlockAt(j & 15, top, j >> 4);
      if (!chunk.getBlockState(pos).is(BlockTags.LOGS)) continue;
      BlockPos foot = foot(chunk, pos);
      if (foot != null) found.add(foot);
    }
    if (found.isEmpty()) {
      trees.remove(key);
    } else {
      trees.put(key, found);
    }
    if (i == 0) {
      trees
        .keySet()
        .removeIf(
          k ->
            here.getChessboardDistance(new ChunkPos(k)) > FAR + 1
        );
    }
  }

  /** The lowest log, if this is a tree and not part of a house */
  @Nullable
  private static BlockPos foot(LevelChunk chunk, BlockPos top) {
    if (!grown(chunk, top)) return null;
    BlockPos.MutableBlockPos pos = top.mutable();
    while (chunk.getBlockState(pos).is(BlockTags.LOGS)) {
      pos.move(Direction.DOWN);
    }
    if (!chunk.getBlockState(pos).is(BlockTags.DIRT)) return null;
    return pos.move(Direction.UP).immutable();
  }

  private static boolean grown(LevelChunk chunk, BlockPos top) {
    BlockState above = chunk.getBlockState(top.above());
    return (
      above.is(BlockTags.LEAVES) &&
      above.hasProperty(LeavesBlock.PERSISTENT) &&
      !above.getValue(LeavesBlock.PERSISTENT)
    );
  }

  /** The nearest one that nobody lives next to */
  @Nullable
  public BlockPos tree() {
    return trees
      .values()
      .stream()
      .flatMap(List::stream)
      .filter(pos -> !hopeless.contains(pos.asLong()))
      .filter(pos -> me.terrain.state(pos) instanceof BlockState state &&
        state.is(BlockTags.LOGS)
      )
      .filter(pos -> !Built.near(me.serverLevel(), pos))
      .min(Comparator.comparingDouble(this::effort))
      .orElse(null);
  }

  private double effort(BlockPos pos) {
    double x = pos.getX() + 0.5 - me.getX();
    double z = pos.getZ() + 0.5 - me.getZ();
    return Math.sqrt(x * x + z * z) + 3 * Math.abs(pos.getY() - me.getY());
  }

  public void giveUp(BlockPos pos) {
    hopeless.add(pos.asLong());
  }

  public void giveUp(Entity one) {
    unreachable.add(one.getId());
  }

  public boolean gaveUp(BlockPos pos) {
    return hopeless.contains(pos.asLong());
  }

  /** The nearest block like this that they can see from here */
  @Nullable
  public BlockPos block(int far, Predicate<BlockState> what) {
    BlockPos eye = BlockPos.containing(me.getEyePosition());
    SectionPos low = SectionPos.of(eye.offset(-far, -far, -far));
    SectionPos high = SectionPos.of(eye.offset(far, far, far));
    return SectionPos.betweenClosedStream(
      low.x(),
      low.y(),
      low.z(),
      high.x(),
      high.y(),
      high.z()
    )
      .flatMap(piece -> inside(piece, what))
      .filter(pos -> pos.closerThan(eye, far + 0.5) && !gaveUp(pos))
      .sorted(Comparator.comparingDouble(eye::distSqr))
      .filter(this::sees)
      .findFirst()
      .orElse(null);
  }

  /** Every block like this in one piece of the world, most have none at all */
  private Stream<BlockPos> inside(
    SectionPos piece,
    Predicate<BlockState> what
  ) {
    LevelChunk chunk = me
      .serverLevel()
      .getChunkSource()
      .getChunkNow(piece.x(), piece.z());
    if (chunk == null) return Stream.empty();
    int index = chunk.getSectionIndexFromSectionY(piece.y());
    if (index < 0 || index >= chunk.getSectionsCount()) return Stream.empty();
    var section = chunk.getSection(index);
    if (section.hasOnlyAir() || !section.maybeHas(what)) return Stream.empty();
    return piece
      .blocksInside()
      .filter(pos -> what.test(chunk.getBlockState(pos)))
      .map(BlockPos::immutable);
  }

  /** Any side of it is in plain view */
  public boolean sees(BlockPos pos) {
    Vec3 eye = me.getEyePosition();
    Vec3 middle = Vec3.atCenterOf(pos);
    for (Direction side : Direction.values()) {
      Vec3 face = middle.relative(side, 0.45);
      // Sides that point away can't be seen anyway
      if (face.distanceToSqr(eye) > middle.distanceToSqr(eye)) continue;
      var hit = me
        .level()
        .clip(
          new ClipContext(
            eye,
            face,
            ClipContext.Block.VISUAL,
            ClipContext.Fluid.NONE,
            me
          )
        );
      if (
        hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos)
      ) {
        return true;
      }
    }
    return false;
  }

  @Nullable
  public <T extends LivingEntity> T animal(
    Class<T> kind,
    double far,
    Predicate<T> which
  ) {
    var box = me.getBoundingBox().inflate(far, 10, far);
    return me
      .level()
      .getEntitiesOfClass(kind, box, which)
      .stream()
      .filter(one -> one.isAlive() && !unreachable.contains(one.getId()))
      .min(Comparator.comparingDouble(me::distanceToSqr))
      .orElse(null);
  }

  /** Things on the ground that nobody has to climb for */
  @Nullable
  public ItemEntity drop(double far, Predicate<ItemEntity> which) {
    var box = me.getBoundingBox().inflate(far, 3, far);
    return drop(box.setMaxY(me.getY() + 2.2), which);
  }

  /** What they lost is worth climbing out of a crater */
  @Nullable
  public ItemEntity lost(double far) {
    return drop(me.getBoundingBox().inflate(far, 6, far), item -> true);
  }

  @Nullable
  private ItemEntity drop(AABB box, Predicate<ItemEntity> which) {
    return me
      .level()
      .getEntitiesOfClass(ItemEntity.class, box, which)
      .stream()
      // What they threw away themselves stays there
      .filter(item -> item.getAge() > 5 && item.getOwner() != me)
      .filter(item -> !Yours.is(item))
      .filter(item -> !gaveUp(item.blockPosition()))
      .min(Comparator.comparingDouble(me::distanceToSqr))
      .orElse(null);
  }

  /** The monster they should worry about first */
  @Nullable
  public Mob danger() {
    if (danger != null && (!danger.isAlive() || danger.isRemoved())) {
      danger = null;
    }
    return danger;
  }

  /** Everything around them that's up to no good */
  public List<Mob> monsters() {
    var box = me.getBoundingBox().inflate(16, 8, 16);
    return me
      .level()
      .getEntitiesOfClass(
        Mob.class,
        box,
        mob -> evil(mob) && me.hasLineOfSight(mob)
      );
  }

  /** One that's after them counts more than one that just stands there */
  @Nullable
  private Mob nearestMonster() {
    var box = me.getBoundingBox().inflate(16, 8, 16);
    Mob nearest = null;
    double close = Double.MAX_VALUE;
    for (Mob mob : me.level().getEntitiesOfClass(Mob.class, box, this::evil)) {
      double far = mob.distanceTo(me) - (mob.getTarget() == me ? 8 : 0);
      if (far >= close || !me.hasLineOfSight(mob)) continue;
      nearest = mob;
      close = far;
    }
    // Whoever gets shot knows where that came from
    if (me.getLastHurtByMob() instanceof Mob mob && mob.isAlive()) {
      boolean closer = mob.distanceTo(me) - 8 < close;
      if (closer && me.hasLineOfSight(mob)) return mob;
    }
    return nearest;
  }

  /** Endermen and spiders in the sun don't want anything from them */
  private boolean evil(Mob mob) {
    if (!mob.isAlive()) return false;
    Entity target = mob.getTarget();
    if (target == me) return true;
    if (!(mob instanceof Enemy)) return false;
    return target == null && mob.canAttack(me) && !peaceful(mob);
  }

  private static boolean peaceful(Mob mob) {
    return switch (mob) {
      case EnderMan man -> true;
      case ZombifiedPiglin pig -> true;
      case Spider spider -> spider.getLightLevelDependentMagicValue() >= 0.5F;
      default -> false;
    };
  }
}
