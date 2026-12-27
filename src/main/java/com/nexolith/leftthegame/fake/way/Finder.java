package com.nexolith.leftthegame.fake.way;

import com.nexolith.leftthegame.fake.way.Ground.Kind;
import com.nexolith.leftthegame.fake.way.Step.Move;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Looks for the quickest way on foot, a little every tick so the game never
 * waits for it. Everything is counted in ticks.
 */
public final class Finder {

  /** What digging through a block costs, or NO */
  public interface Digger {
    float ticks(int x, int y, int z, BlockState state);
  }

  public static final float NO = Float.POSITIVE_INFINITY;
  static final float WALK = 4.6F;

  private static final float SWIM = 10;
  /** Nobody dives if there's another way, and never without enough air */
  private static final float DIVE = 15;
  private static final float BREATH = 200;
  /** Everything takes a bit longer down there than it looks */
  private static final float HEAVY = 1.3F;
  private static final float JUMP = 3;
  private static final float CLIMB = 8.5F;
  private static final float[] FALL = { 0, 5, 7, 9, 12, 15, 17, 19, 21 };
  /** Deeper falls hurt, so that's only for when there's no better way */
  private static final int SAFE = 3;
  private static final float HURT = 40;
  /** For every time they got stuck there already */
  private static final float STUCK = 300;
  /** Jumps and puts a block down, that needs a moment */
  private static final float PILE = 30;
  /** For every bit of water while they're afraid of it */
  static final float SCARY = 100;
  /** For every step close to what they just ran away from */
  private static final float CLOSE = 40;

  private final Terrain terrain;
  private final Goal goal;
  @Nullable
  private final Digger digger;
  private final int deepest;
  private final int limit;
  /** How many blocks they can put under their feet */
  private final int blocks;
  /** Above 1 goes for the first good way instead of the best one */
  private final float greed;
  /** What water costs on top, rather they walk all around a lake */
  private final float scary;
  /** Something waits there, so they go around it */
  @Nullable
  private final BlockPos danger;
  /** They're on land, and half a way that ends in the water is no way */
  private final boolean stays;
  /** Where they got stuck, and how often */
  private final Long2IntMap bad;

  private final Long2IntOpenHashMap known = new Long2IntOpenHashMap();
  private long[] cells = new long[512];
  private float[] cost = new float[512];
  private float[] total = new float[512];
  /** For how long they've been under water when they get there */
  private float[] air = new float[512];
  /** Blocks used on the way there */
  private int[] used = new int[512];
  private int[] from = new int[512];
  private byte[] how = new byte[512];
  /** Where a cell sits in the heap, -1 once it's done */
  private int[] place = new int[512];
  private int count;

  private int[] heap = new int[256];
  private int waiting;

  private int closest;
  private float closestLeft;
  private int found = -1;
  private boolean over;

  // The cell that's being looked at
  private int node;
  private int x;
  private int y;
  private int z;
  private float floor;
  /** Digging takes much longer under water, and while swimming as well */
  private float slow;
  /** They can't breathe there */
  private boolean under;

  public Finder(
    ServerLevel level,
    BlockPos start,
    Goal goal,
    @Nullable Digger digger,
    int deepest,
    int limit,
    int blocks,
    float greed,
    float held,
    float scary,
    @Nullable BlockPos danger,
    Long2IntMap bad
  ) {
    terrain = new Terrain(level);
    this.goal = goal;
    this.digger = digger;
    this.deepest = deepest;
    this.limit = limit;
    this.blocks = blocks;
    this.greed = greed;
    this.danger = danger;
    this.bad = bad;
    stays = scary > 0 && !wet(start);
    // Once they're in there, digging isn't any better than swimming
    this.scary = stays ? scary : Math.min(scary, SCARY) / 3;
    known.defaultReturnValue(-1);
    closestLeft = NO;
    reach(start.getX(), start.getY(), start.getZ(), 0, -1, Move.WALK);
    air[0] = held;
    // Any place with air is better than this one
    if (held > 0 || wet(start.above())) closestLeft = NO;
  }

  private boolean wet(BlockPos pos) {
    return terrain.ground(pos).is(Kind.WATER);
  }

  /** True once it knows, or gave up */
  public boolean think(int steps) {
    terrain.refresh();
    while (!over && steps-- > 0) {
      if (waiting == 0 || count > limit) {
        over = true;
        break;
      }
      node = pop();
      x = BlockPos.getX(cells[node]);
      y = BlockPos.getY(cells[node]);
      z = BlockPos.getZ(cells[node]);
      if (there()) {
        found = node;
        over = true;
        break;
      }
      look();
    }
    return over;
  }

  private boolean there() {
    if (goal instanceof Goal.Air && node > 0 && air[node] == 0) return true;
    // Down there they need some air for the way back as well
    boolean enough = node == 0 || air[node] < BREATH / 2;
    return enough && goal.reached(x, y, z);
  }

  public boolean found() {
    return found >= 0;
  }

  /** No way out of here on foot, like at the bottom of a hole */
  public boolean cramped() {
    return found < 0 && waiting == 0 && count < 1200;
  }

  /** How long the way takes, in ticks */
  float takes() {
    return cost[found >= 0 ? found : closest];
  }

  /** What's still missing at the end of the way, in ticks */
  public float left() {
    return found >= 0 ? 0 : closestLeft;
  }

  /**
   * The way there, or as close as it gets if that brings them any closer.
   * Null if there's no point in going.
   */
  @Nullable
  public List<Step> way() {
    int end = found >= 0 ? found : closest;
    if (end == 0 && found < 0) return null;
    List<Step> way = new ArrayList<>();
    terrain.refresh();
    for (int i = end; i >= 0; i = from[i]) {
      int x = BlockPos.getX(cells[i]);
      int y = BlockPos.getY(cells[i]);
      int z = BlockPos.getZ(cells[i]);
      Ground ground = terrain.ground(x, y, z);
      float floor = ground.is(Kind.LOW) ? ground.top() : 0;
      way.add(new Step(x, y, z, floor, Move.values()[how[i]]));
    }
    return way.reversed();
  }

  private void look() {
    Ground here = terrain.ground(x, y, z);
    floor = here.is(Kind.LOW) ? here.top() : 0;
    float before = cost[node];
    boolean swims = here.is(Kind.WATER);
    slow = terrain.ground(x, y + 1, z).is(Kind.WATER) ? 5 : 1;
    under = slow > 1 || air[node] > 0;
    if (swims && !terrain.ground(x, y - 1, z).is(Kind.FULL)) slow *= 5;
    for (Direction side : Direction.Plane.HORIZONTAL) {
      if (!passes(here, x, y, z, side)) continue;
      straight(side, before, swims);
    }
    if (!swims) {
      diagonal(1, 1, before);
      diagonal(1, -1, before);
      diagonal(-1, 1, before);
      diagonal(-1, -1, before);
    }
    if (used[node] < blocks && piles(here)) {
      reach(x, y + 1, z, before + PILE, node, Move.PILE);
    }
    if (swims && terrain.ground(x, y + 1, z).is(Kind.WATER)) {
      // Their head needs room as well
      float ticks = before + SWIM / 2 + clear(x, y + 2, z);
      reach(x, y + 1, z, ticks, node, Move.SWIM);
    }
    if (here.is(Kind.LADDER) && terrain.ground(x, y + 2, z).open()) {
      reach(x, y + 1, z, before + CLIMB, node, Move.CLIMB);
    }
    if (terrain.ground(x, y - 1, z).is(Kind.LADDER)) {
      reach(x, y - 1, z, before + CLIMB, node, Move.CLIMB);
    }
    if (swims && terrain.ground(x, y - 1, z).is(Kind.WATER)) {
      reach(x, y - 1, z, before + SWIM / 2 + DIVE, node, Move.SWIM);
    }
  }

  /** Room for a jump, and nothing in the way of the block */
  private boolean piles(Ground here) {
    if (!here.is(Kind.OPEN)) return false;
    if (!terrain.ground(x, y + 2, z).is(Kind.OPEN)) return false;
    BlockState state = terrain.state(x, y, z);
    return state != null && state.canBeReplaced();
  }

  private void straight(Direction side, float before, boolean swims) {
    int nx = x + side.getStepX();
    int nz = z + side.getStepZ();
    Ground next = terrain.ground(nx, y, nz);
    if (!passes(next, nx, y, nz, side)) return;

    // Same height
    float to = stand(nx, y, nz);
    if (to >= 0) {
      float room = room(nx, y, nz, to);
      float ticks = before + pace(next, swims) + room;
      if (to - floor > 0.6F) ticks += JUMP + clear(x, y + 2, z);
      Move move = swims && next.is(Kind.WATER)
        ? Move.SWIM
        : to - floor > 0.6F ? Move.JUMP : Move.WALK;
      reach(nx, y, nz, ticks + manners(nx, y, nz), node, move);
    } else if (next.open() && terrain.ground(nx, y + 1, nz).open()) {
      drop(nx, nz, before + WALK);
      if (!swims && floor == 0) leap(side, nx, nz, before);
    }

    // One up
    to = stand(nx, y + 1, nz);
    if (to >= 0 && 1 + to - floor <= 1.25F) {
      boolean jump = 1 + to - floor > 0.6F;
      float ticks = before + WALK + room(nx, y + 1, nz, to);
      if (jump) ticks += JUMP + clear(x, y + 2, z);
      if (swims) ticks += SWIM;
      ticks += manners(nx, y + 1, nz);
      if (!undermined(nx, y, nz)) {
        reach(nx, y + 1, nz, ticks, node, jump ? Move.JUMP : Move.WALK);
      }
    }

    // One down through solid ground, the stairs people dig into a hill
    if (digger != null && terrain.ground(nx, y - 1, nz).is(Kind.FULL)) {
      float ticks = clear(nx, y - 1, nz) + clear(nx, y, nz);
      ticks += clear(nx, y + 1, nz);
      if (ticks < NO && terrain.ground(nx, y - 2, nz).is(Kind.FULL)) {
        ticks += before + WALK + FALL[1];
        reach(nx, y - 1, nz, ticks, node, Move.DROP);
      }
    }
  }

  /** This floor would be gone, dug away a few steps earlier */
  private boolean undermined(int nx, int below, int nz) {
    if (digger == null) return false;
    int i = node;
    for (int back = 0; back < 4 && i >= 0; back++) {
      long cell = cells[i];
      int up = below - BlockPos.getY(cell);
      if (
        BlockPos.getX(cell) == nx &&
        BlockPos.getZ(cell) == nz &&
        up >= 0 &&
        up <= 2
      ) {
        return true;
      }
      i = from[i];
    }
    return false;
  }

  /** Falls until there's ground, or water at any depth */
  private void drop(int nx, int nz, float ticks) {
    for (int down = 1; down < FALL.length; down++) {
      Ground next = terrain.ground(nx, y - down, nz);
      if (next.is(Kind.WATER)) {
        reach(nx, y - down, nz, ticks + FALL[down] + 4, node, Move.DROP);
        return;
      }
      if (down > deepest) return;
      float to = stand(nx, y - down, nz);
      if (to >= 0 && (next.open() || next.is(Kind.LOW))) {
        ticks += FALL[down] + manners(nx, y - down, nz);
        int hurts = Math.max(0, down - SAFE);
        ticks += hurts * hurts * HURT;
        reach(nx, y - down, nz, ticks, node, Move.DROP);
        return;
      }
      if (!next.open()) return;
    }
  }

  private void leap(Direction side, int nx, int nz, float before) {
    int fx = nx + side.getStepX();
    int fz = nz + side.getStepZ();
    if (!terrain.ground(x, y + 2, z).open()) return;
    if (!terrain.ground(nx, y + 2, nz).open()) return;
    if (!terrain.ground(fx, y + 2, fz).open()) return;
    // Only over real holes, one step down and up again is easier
    if (terrain.ground(nx, y - 1, nz).is(Kind.LOW)) return;
    if (terrain.ground(nx, y - 2, nz).is(Kind.FULL)) return;
    if (!terrain.stands(fx, y, fz)) return;
    if (!terrain.ground(fx, y, fz).is(Kind.OPEN)) return;
    // Needs a step to get going
    int bx = x - side.getStepX();
    int bz = z - side.getStepZ();
    if (!terrain.stands(bx, y, bz)) return;
    reach(fx, y, fz, before + 2 * WALK + 8, node, Move.LEAP);
  }

  private void diagonal(int dx, int dz, float before) {
    if (!wide(x + dx, z) || !wide(x, z + dz)) return;
    int nx = x + dx;
    int nz = z + dz;
    Ground next = terrain.ground(nx, y, nz);
    if (next.is(Kind.DOOR) || !terrain.ground(nx, y + 1, nz).open()) return;
    float walk = WALK * 1.414F;
    if (next.is(Kind.LOW) || next.open()) {
      if (terrain.stands(nx, y, nz)) {
        float to = next.is(Kind.LOW) ? next.top() : 0;
        if (Math.abs(to - floor) > 0.6F) return;
        if (to > 0.2F && !terrain.ground(nx, y + 2, nz).open()) return;
        Move move = next.is(Kind.WATER) ? Move.SWIM : Move.WALK;
        float ticks = next.is(Kind.WATER) ? SWIM * 1.414F : walk;
        ticks += before + manners(nx, y, nz);
        reach(nx, y, nz, ticks, node, move);
      } else if (next.open()) {
        drop(nx, nz, before + walk);
      }
    }
  }

  /** Nothing to catch a shoulder on when cutting this corner */
  private boolean wide(int x, int z) {
    Ground feet = terrain.ground(x, y, z);
    if (feet.is(Kind.DOOR)) return false;
    if (!feet.open() && !(feet.is(Kind.LOW) && feet.top() <= 0.5F)) {
      return false;
    }
    Ground head = terrain.ground(x, y + 1, z);
    return head.open() && !head.is(Kind.DOOR);
  }

  /** Where feet end up in this cell, below 0 if there's nothing to stand on */
  private float stand(int x, int y, int z) {
    Ground cell = terrain.ground(x, y, z);
    return switch (cell.kind()) {
      case LOW -> cell.top();
      case WATER, LADDER -> 0;
      case OPEN, DOOR -> terrain.ground(x, y - 1, z).is(Kind.FULL) ? 0 : -1;
      // Dripstone and the like can be dug away, the digger knows
      case FULL, BAD -> digger != null &&
        terrain.ground(x, y - 1, z).is(Kind.FULL)
        ? 0
        : -1;
      default -> -1;
    };
  }

  private float room(int x, int y, int z, float floor) {
    Ground feet = terrain.ground(x, y, z);
    float ticks = feet.is(Kind.LOW) ? 0 : clear(x, y, z);
    ticks += clear(x, y + 1, z);
    if (floor > 0.2F) ticks += clear(x, y + 2, z);
    return ticks;
  }

  private float clear(int x, int y, int z) {
    BlockState state = terrain.state(x, y, z);
    if (state == null) return NO;
    Ground ground = Ground.of(state);
    if (ground.is(Kind.DOOR)) return 8;
    if (ground.open()) return 0;
    return digger == null ? NO : digger.ticks(x, y, z, state) * slow;
  }

  /** Doors and gates only let you through one way */
  private boolean passes(Ground ground, int x, int y, int z, Direction side) {
    if (!ground.is(Kind.DOOR)) return true;
    BlockState state = terrain.state(x, y, z);
    if (state == null) return false;
    Direction faces;
    if (state.getBlock() instanceof DoorBlock) {
      faces = state.getValue(DoorBlock.FACING);
    } else if (state.getBlock() instanceof FenceGateBlock) {
      faces = state.getValue(HorizontalDirectionalBlock.FACING);
    } else {
      return false;
    }
    return faces.getAxis() == side.getAxis();
  }

  private static float pace(Ground next, boolean swims) {
    return swims || next.is(Kind.WATER) ? SWIM : WALK;
  }

  /** Keeps off fields and treetops, and away from what burns or stings */
  private float manners(int x, int y, int z) {
    float ticks = 0;
    BlockState below = terrain.state(x, y - 1, z);
    if (below != null && below.is(BlockTags.LEAVES)) ticks += 6;
    BlockState feet = terrain.state(x, y, z);
    if (feet != null && feet.is(Blocks.FARMLAND)) ticks += 30;
    if (terrain.ground(x, y + 1, z).is(Kind.WATER)) ticks += DIVE;
    for (Direction side : Direction.Plane.HORIZONTAL) {
      int nx = x + side.getStepX();
      int nz = z + side.getStepZ();
      if (terrain.ground(nx, y, nz).is(Kind.BAD)) ticks += 12;
    }
    return ticks;
  }

  private void reach(int x, int y, int z, float ticks, int from, Move how) {
    if (!(ticks < NO)) return;
    float left = goal.left(x, y, z);
    if (left == NO) return;
    float held = 0;
    if (from >= 0 && (under || terrain.ground(x, y + 1, z).is(Kind.WATER))) {
      float takes = Math.max(SWIM / 2, ticks - cost[from] - DIVE);
      held = air[from] + HEAVY * takes;
      if (held > BREATH && !(goal instanceof Goal.Air)) return;
      if (!floods(x, y + 1, z)) held = 0;
    }
    long cell = BlockPos.asLong(x, y, z);
    ticks += STUCK * bad.get(cell);
    boolean scares = scary > 0 && terrain.ground(x, y, z).is(Kind.WATER);
    if (scares) ticks += scary;
    if (danger != null && danger.distToLowCornerSqr(x, y, z) < 64) {
      ticks += CLOSE;
    }
    if (ticks == NO) return;
    int i = known.get(cell);
    if (i < 0) {
      i = count++;
      if (i == cells.length) grow();
      known.put(cell, i);
      cells[i] = cell;
      place[i] = waiting;
      if (waiting == heap.length) heap = Arrays.copyOf(heap, waiting * 2);
      heap[waiting++] = i;
    } else if (place[i] < 0 || ticks >= cost[i]) {
      return;
    }
    cost[i] = ticks;
    air[i] = held;
    used[i] = from < 0 ? 0 : used[from] + (how == Move.PILE ? 1 : 0);
    total[i] = ticks + left * greed;
    this.from[i] = from;
    this.how[i] = (byte) how.ordinal();
    // Half a way never ends where they can't breathe
    boolean ends = held == 0 && !(scares && stays);
    if (ends && left < closestLeft) {
      closestLeft = left;
      closest = i;
    }
    rise(place[i]);
  }

  /** Water runs into everything that gets dug next to it, but never up */
  private boolean floods(int x, int y, int z) {
    Ground head = terrain.ground(x, y, z);
    if (head.open()) return head.is(Kind.WATER);
    if (under && y <= this.y + 1) return true;
    for (Direction side : Direction.values()) {
      if (side == Direction.DOWN) continue;
      int nx = x + side.getStepX();
      int nz = z + side.getStepZ();
      if (terrain.ground(nx, y + side.getStepY(), nz).is(Kind.WATER)) {
        return true;
      }
    }
    return false;
  }

  private void grow() {
    int size = cells.length * 2;
    cells = Arrays.copyOf(cells, size);
    cost = Arrays.copyOf(cost, size);
    total = Arrays.copyOf(total, size);
    air = Arrays.copyOf(air, size);
    used = Arrays.copyOf(used, size);
    from = Arrays.copyOf(from, size);
    how = Arrays.copyOf(how, size);
    place = Arrays.copyOf(place, size);
  }

  private int pop() {
    int first = heap[0];
    place[first] = -1;
    int last = heap[--waiting];
    if (waiting > 0) {
      heap[0] = last;
      place[last] = 0;
      sink(0);
    }
    return first;
  }

  private void rise(int at) {
    int i = heap[at];
    while (at > 0) {
      int above = (at - 1) / 2;
      if (total[heap[above]] <= total[i]) break;
      heap[at] = heap[above];
      place[heap[at]] = at;
      at = above;
    }
    heap[at] = i;
    place[i] = at;
  }

  private void sink(int at) {
    int i = heap[at];
    while (true) {
      int below = 2 * at + 1;
      if (below >= waiting) break;
      if (below + 1 < waiting && total[heap[below + 1]] < total[heap[below]]) {
        below++;
      }
      if (total[i] <= total[heap[below]]) break;
      heap[at] = heap[below];
      place[heap[at]] = at;
      at = below;
    }
    heap[at] = i;
    place[i] = at;
  }
}
