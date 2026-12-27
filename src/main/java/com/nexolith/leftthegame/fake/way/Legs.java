package com.nexolith.leftthegame.fake.way;

import com.nexolith.leftthegame.fake.body.Bag;
import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.body.Hands;
import com.nexolith.leftthegame.fake.body.Keys;
import com.nexolith.leftthegame.fake.body.Mouse;
import com.nexolith.leftthegame.fake.way.Ground.Kind;
import com.nexolith.leftthegame.fake.way.Step.Move;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Gets someone to a place by pressing keys, the way people walk */
public final class Legs {

  public enum State {
    STILL,
    GOING,
    THERE,
    LOST,
  }

  public enum Pace {
    WALK,
    /** Runs when it's far */
    NORMAL,
    RUN,
  }

  /** Places to think about each tick */
  private static final int THINK = 350;
  /** Ticks until they try the places again where they got stuck */
  private static final int FORGETS = 6000;
  /** After a minute in a hole nobody asks whose dirt it is */
  private static final int LOCKED = 1200;
  /** Stone by hand takes longer, and nobody does that while they run */
  private static final int HURRY = 100;
  /** And for a minute they go around whatever was after them */
  private static final int AVOIDS = 1200;
  /** What a current does compared to their own swimming */
  private static final double PUSH = 0.7;

  private final Body body;
  private final RandomSource random;

  private State state = State.STILL;
  @Nullable
  private Goal goal;
  private Pace pace = Pace.NORMAL;
  private boolean dig;
  /** Sits in a hole, so they dig even if that wasn't the plan */
  private boolean trapped;
  /** Not even with their hands, so they put blocks under their feet */
  private boolean piles;
  /** Since when there's no way out at all, or 0 */
  private int locked;

  @Nullable
  private Finder finder;
  /** Where to go after this part of the way, so nobody has to stop for it */
  @Nullable
  private Finder ahead;
  @Nullable
  private List<Step> way;
  private boolean partly;
  /** How close half a way got them so far, in ticks */
  private float closest;
  /** The step they're heading for */
  private int at;
  /** Ticks until even the most stubborn give up on this way */
  private float patience;

  private int wait;
  private int tries;
  private int stuck;
  /** Where they got stuck, and how often */
  private final Long2IntOpenHashMap bad = new Long2IntOpenHashMap();
  private int dodge;
  /** Where they ran away from something, and until when they think of it */
  @Nullable
  private BlockPos danger;
  private int until;
  /** Too far from where they'd dig, so back there first */
  private boolean off;
  /** Bumped into a corner, so no shortcuts for a moment */
  private int careful;
  /** Nothing to bump into on the straight line to the next step */
  private boolean clear;
  private Vec3 lastSeen = Vec3.ZERO;
  private int lastAt;
  private int sinceMoved;
  private int glance;
  private float glanceBy;
  private float lowered;
  @Nullable
  private BlockPos behind;

  public Legs(Body body) {
    this.body = body;
    random = body.getRandom();
    lowered = body.habits.lowered();
  }

  /** Can be called every tick, only a new goal makes them think again */
  public State go(Goal goal, Pace pace, boolean dig) {
    this.pace = pace;
    if (!goal.equals(this.goal) || dig != this.dig) {
      this.goal = goal;
      this.dig = dig;
      trapped = false;
      piles = false;
      body.hands.stuck = false;
      state = State.GOING;
      closest = Finder.NO;
      patience = Finder.NO;
      tries = 0;
      wait = 0;
      search();
    }
    return state;
  }

  public void stop() {
    body.hands.stuck = false;
    goal = null;
    finder = null;
    ahead = null;
    way = null;
    state = State.STILL;
  }

  /** Suddenly somewhere else, so the old way leads nowhere */
  public void moved() {
    if (state != State.GOING) return;
    way = null;
    finder = null;
    ahead = null;
    wait = 5 + random.nextInt(10);
  }

  /** They just ran away from something over there, or it's dead now */
  public void avoid(@Nullable BlockPos danger) {
    this.danger = danger;
    until = body.tickCount + AVOIDS;
  }

  /** Where nobody goes who saw what's there */
  @Nullable
  public BlockPos danger() {
    return body.tickCount < until ? danger : null;
  }

  public State state() {
    return state;
  }

  public boolean going() {
    return state == State.GOING;
  }

  /** Knows where to go already */
  public boolean moving() {
    return going() && way != null;
  }

  public void tick() {
    if (body.tickCount % FORGETS == 0) bad.clear();
    if (goal == null || state != State.GOING) return;
    if (body.isUsingItem() && way == null) return;
    if (finder != null && finder.think(THINK)) {
      if (finder.cramped() && digsOut()) return;
      way = finder.way();
      partly = !finder.found();
      if (leaves()) locked = 0;
      // Going in circles around a mountain leads nowhere
      if (partly && way != null) {
        boolean closer = finder.left() < closest - 2 * Finder.WALK;
        if (goal.strict() || !closer) way = null;
        closest = Math.min(closest, finder.left());
      }
      patience = Math.min(patience, 400 + 3 * finder.takes());
      finder = null;
      at = 1;
      sinceMoved = 0;
      if (way == null) fail();
    }
    if (way == null) {
      if (finder == null && state == State.GOING && --wait <= 0) search();
      wonder();
      return;
    }
    advance();
    if (way == null) return;
    if (--patience < 0) {
      giveUp();
      return;
    }
    if (partly) thinkAhead();
    if (at >= way.size()) {
      if (partly) {
        way = null;
        patience = Finder.NO;
        finder = ahead != null ? ahead : finder(feet(), held());
        ahead = null;
      } else {
        arrive();
      }
      return;
    }
    Step last = way.get(at - 1);
    Step next = way.get(at);
    off = false;
    if (next.how() == Move.PILE) {
      pile(last);
      return;
    }
    if (busy(last, next)) {
      sinceMoved = 0;
      if (body.isInWater()) hold(last);
      return;
    }
    if (gone(next)) {
      again();
      return;
    }
    if (hurts(next)) {
      search();
      return;
    }
    // To the middle of the hole first, then up
    walk(off || ducks(next) ? last : next);
    if (next.how() == Move.WALK) bumped();
    watch();
  }

  /** Looks around while they think about where to go */
  private void wonder() {
    if (++sinceMoved < 12 || body.mouse.taken()) return;
    sinceMoved = random.nextInt(8) - 18;
    float yaw = body.getYRot() + 50 * (float) random.nextGaussian();
    body.mouse.follow(yaw, 10 * (float) random.nextGaussian(), 6);
  }

  /** There is a way out of here */
  private boolean leaves() {
    if (body.hands.stuck) return false;
    if (partly || way == null) return !finder.cramped();
    return !way.getLast().pos().closerThan(feet(), 12);
  }

  /** Nobody thinks of that while something's after them */
  private boolean digsOut() {
    if (goal.strict() || pace == Pace.RUN) return false;
    if (dig || trapped) {
      // Whoever only stays out of the water isn't locked in
      if (locked == 0 || scary() == Finder.NO) locked = body.tickCount;
      if (!piles && body.bag.has(Bag::rubble)) {
        piles = true;
      } else if (!body.hands.stuck && body.tickCount - locked > LOCKED) {
        body.hands.stuck = true;
      } else {
        return false;
      }
    }
    trapped = true;
    search();
    return true;
  }

  /** A jump, and a block where their feet just were */
  private void pile(Step last) {
    if (at != lastAt) sinceMoved = 0;
    lastAt = at;
    if (++sinceMoved > 100) {
      sinceMoved = 0;
      again();
      return;
    }
    Vec3 to = last.center().subtract(body.position());
    if (body.onGround() && to.horizontalDistance() > 0.2) {
      center(to, 0.1);
      return;
    }
    body.mouse.turn(body.getYRot(), 87, 4);
    if (!body.bag.hold(Bag::rubble)) return;
    if (body.onGround()) {
      body.keys.jump = body.getXRot() > 75;
    } else if (to.y < -1) {
      body.hands.place(last.pos(), Bag::rubble);
    }
  }

  private void search() {
    if (goal == null) return;
    way = null;
    ahead = null;
    finder = finder(feet(), held());
  }

  /** For how many ticks they've been holding their breath */
  private int held() {
    if (!body.isEyeInFluid(FluidTags.WATER)) return 0;
    return body.getMaxAirSupply() - body.getAirSupply();
  }

  /**
   * How deep they dare to jump. Some trees and roofs are high, and a few hearts
   * less are better than living up there
   */
  private int deepest() {
    int left = tries < 2 ? 8 : 3;
    return 3 + Mth.clamp((int) body.getHealth() - left, 0, 5);
  }

  private Finder finder(BlockPos from, int held) {
    return new Finder(
      body.serverLevel(),
      from,
      goal,
      dig || trapped ? this::digs : null,
      deepest(),
      goal.most(),
      piles ? body.bag.count(Bag::rubble) : 0,
      // Whoever found nothing just heads straight for it next time
      1.1F + 1.5F * tries,
      held,
      scary(),
      // While they run there are more important things
      pace == Pace.RUN ? null : danger(),
      bad
    );
  }

  private float digs(int x, int y, int z, BlockState state) {
    float ticks = body.hands.digTicks(x, y, z, state);
    return pace == Pace.RUN && ticks > HURRY ? Finder.NO : ticks;
  }

  /** Whoever got hurt in there stays out until they feel better */
  private float scary() {
    if (!body.person.wary()) return 0;
    boolean runs = pace == Pace.RUN;
    // They're in there already, so just the shortest way out
    if (runs && body.isInWater()) return 0;
    return body.getHealth() < 16 && !runs ? Finder.NO : Finder.SCARY;
  }

  private void thinkAhead() {
    if (ahead != null) {
      ahead.think(THINK);
    } else if (way.size() - at < 16) {
      ahead = finder(way.getLast().pos(), 0);
    }
  }

  /** Nothing leads there right now, thinks again a few times */
  private void fail() {
    way = null;
    if (++tries > 2 || (goal != null && goal.strict())) {
      state = State.LOST;
      return;
    }
    wait = pace == Pace.RUN ? 2 : 10 + random.nextInt(20);
  }

  private void giveUp() {
    way = null;
    state = State.LOST;
  }

  private void arrive() {
    way = null;
    state = State.THERE;
  }

  /** The cell their feet are in, or hang over while they stand on an edge */
  public BlockPos feet() {
    BlockPos here = body.blockPosition();
    Terrain terrain = body.terrain;
    if (terrain.stands(here)) return here;
    if (!body.onGround()) {
      // In the middle of a jump, so wherever they'll land
      for (int down = 1; down < 6; down++) {
        if (terrain.stands(here.below(down))) return here.below(down);
      }
      return here;
    }
    // Paths and fields are a bit lower than the block they count as
    if (terrain.stands(here.above())) return here.above();
    AABB box = body.getBoundingBox();
    BlockPos best = here;
    double least = Double.MAX_VALUE;
    for (double x : new double[] { box.minX, box.maxX }) {
      for (double z : new double[] { box.minZ, box.maxZ }) {
        BlockPos edge = BlockPos.containing(x, body.getY(), z);
        double far = edge.distToCenterSqr(body.position());
        if (far >= least || !terrain.stands(edge)) continue;
        least = far;
        best = edge;
      }
    }
    return best;
  }

  private void advance() {
    Vec3 me = body.position();
    int size = way.size();
    boolean wet = body.isInWater();
    for (int i = Math.min(at + 3, size - 1); i >= at; i--) {
      Step step = way.get(i);
      Vec3 spot = step.center();
      double flat = Math.hypot(me.x - spot.x, me.z - spot.z);
      double close = i == size - 1 || careful > 0 ? 0.3 : 0.4;
      double high = wet || step.how() == Move.CLIMB ? 1 : 0.6;
      if (wet && i == size - 1) {
        // For air it has to be all the way up, and not under an edge
        high = 0.5;
        close = 0.18;
      }
      // In the middle of a jump, and the block isn't there yet
      if (step.how() == Move.PILE && !body.onGround()) continue;
      // Floats right below, with the ceiling still in the way
      if (wet && me.y < spot.y - 0.2 && !roomy(step)) continue;
      if (flat < close && Math.abs(me.y - spot.y) < high) {
        at = i + 1;
        tries = 0;
        break;
      }
    }
    if (goal != null && goal instanceof Goal.Reach && body.onGround()) {
      if (goal.reached(feet())) at = size;
    }
    if (at >= size) return;
    clear = true;
    if (careful > 0) careful--;
    int y = Mth.floor(me.y + 0.01);
    if (!body.onGround() || !plain(way.get(at), y)) return;
    clear = straight(me, way.get(at));
    // As far as a straight line goes, corners get cut on the way
    if (careful > 0 || !clear) return;
    for (int i = at + 1; i < size && i <= at + 8; i++) {
      if (!plain(way.get(i), y) || !straight(me, way.get(i))) break;
      at = i;
    }
  }

  /** Caught a shoulder somewhere: back onto the path, then on */
  private void bumped() {
    if (!body.horizontalCollision || careful > 0 || !body.onGround()) return;
    if (body.getDeltaMovement().horizontalDistance() > 0.06) return;
    careful = 20;
    double best = Double.MAX_VALUE;
    int from = Math.max(1, at - 9);
    for (int i = at; i >= from; i--) {
      double far = way.get(i).center().distanceToSqr(body.position());
      if (far >= best) continue;
      best = far;
      at = i;
    }
  }

  /** Room for the head, without digging */
  private boolean roomy(Step step) {
    Ground ground = body.terrain.ground(step.pos().above());
    return ground.open() || ground.is(Kind.LOW);
  }

  private boolean plain(Step step, int y) {
    return step.how() == Move.WALK && step.y() == y;
  }

  /** Shoulders and feet fit all along the line */
  private boolean straight(Vec3 from, Step to) {
    double dx = to.x() + 0.5 - from.x;
    double dz = to.z() + 0.5 - from.z;
    int steps = Mth.ceil(Math.hypot(dx, dz) / 0.35);
    for (int i = 1; i <= steps; i++) {
      double x = from.x + (dx * i) / steps;
      double z = from.z + (dz * i) / steps;
      for (int side = 0; side < 4; side++) {
        int cx = Mth.floor(x + (side < 2 ? 0.42 : -0.42));
        int cz = Mth.floor(z + (side % 2 == 0 ? 0.42 : -0.42));
        Ground feet = body.terrain.ground(cx, to.y(), cz);
        if (!feet.is(Kind.OPEN) && !feet.is(Kind.LOW)) return false;
        if (feet.is(Kind.LOW) && feet.top() > 0.55F) return false;
        if (!body.terrain.stands(cx, to.y(), cz)) return false;
      }
    }
    return true;
  }

  /** Digging or opening something that's in the way */
  private boolean busy(Step last, Step next) {
    if (closeBehind()) return true;
    Vec3 me = body.position();
    boolean near =
      Math.abs(me.x - last.x() - 0.5) < 0.8 &&
      Math.abs(me.z - last.z() - 0.5) < 0.8;
    BlockPos to = next.pos();
    for (BlockPos pos : new BlockPos[] { to, last.pos() }) {
      if (shut(pos, last, next)) {
        if (me.distanceToSqr(Vec3.atBottomCenterOf(pos)) > 6) return false;
        if (body.hands.use(pos)) behind = pos;
        return true;
      }
    }
    int high = Math.max(last.y(), next.y()) + 1;
    if (next.how() == Move.JUMP) {
      if (blocks(last.pos().atY(high), near)) return true;
    }
    for (int y = high; y >= next.y(); y--) {
      if (blocks(to.atY(y), near)) return true;
    }
    return false;
  }

  private boolean blocks(BlockPos pos, boolean near) {
    BlockState state = body.terrain.state(pos);
    if (state == null) return false;
    Ground ground = Ground.of(state);
    if (ground.open() || ground.is(Kind.LOW)) return false;
    if (!dig && !trapped) {
      // Something got built here in the meantime
      if (near) search();
      return near;
    }
    if (!near) {
      off = true;
      return false;
    }
    // Lava ran in, or somebody put something there
    boolean may = body.hands.may(pos, state);
    if (!may || body.hands.dig(pos) == Hands.Work.STUCK) again();
    return true;
  }

  /** A closed door between these two steps */
  private boolean shut(BlockPos pos, Step last, Step next) {
    BlockState state = body.terrain.state(pos);
    if (state == null) return false;
    boolean open;
    if (state.getBlock() instanceof DoorBlock) {
      open = state.getValue(DoorBlock.OPEN);
      var faces = state.getValue(DoorBlock.FACING);
      // The leaf sits on the side it was placed from
      boolean along = faces.getAxis() ==
        (last.x() != next.x() ? Axis.X : Axis.Z);
      if (!along) open = !open;
    } else if (state.getBlock() instanceof FenceGateBlock) {
      open = state.getValue(FenceGateBlock.OPEN);
    } else {
      return false;
    }
    return !open;
  }

  /** Most people shut the door again */
  private boolean closeBehind() {
    if (behind == null) return false;
    double far = body.position().distanceTo(Vec3.atBottomCenterOf(behind));
    if (far < 1.1) return false;
    BlockState state = body.terrain.state(behind);
    boolean open =
      state != null &&
      ((state.getBlock() instanceof DoorBlock &&
          state.getValue(DoorBlock.OPEN)) ||
        (state.getBlock() instanceof FenceGateBlock &&
          state.getValue(FenceGateBlock.OPEN)));
    if (!open || far > 2.6 || pace == Pace.RUN) {
      behind = null;
      return false;
    }
    if (body.hands.use(behind)) behind = null;
    return true;
  }

  /** The floor there got dug away, or they fell off the way themselves */
  private boolean gone(Step next) {
    if (!body.onGround() || body.isInWater()) return false;
    if (next.how() == Move.CLIMB) return false;
    if (next.y() + next.floor() > body.getY() + 1.3) return true;
    return (
      body.terrain.ground(next.pos()).is(Kind.OPEN) &&
      !body.terrain.ground(next.pos().below()).is(Kind.FULL)
    );
  }

  /** One drop too many since they looked for this way */
  private boolean hurts(Step next) {
    if (next.how() != Move.DROP || !body.onGround()) return false;
    int deep = way.get(at - 1).y() - next.y() - 3;
    if (deep <= 0 || deep < body.getHealth()) return false;
    return !body.terrain.ground(next.pos()).is(Kind.WATER);
  }

  /** Half under something low, so nobody can jump or swim up from here */
  private boolean ducks(Step next) {
    double up = next.y() + next.floor() - body.getY();
    if (up < 0.55) return false;
    if (!body.isInWater()) {
      if (next.how() != Move.JUMP || !body.onGround()) return false;
      up = 1.2;
    }
    AABB box = body.getBoundingBox().move(0, up, 0);
    return !body.serverLevel().noCollision(body, box);
  }

  private void walk(Step next) {
    Keys keys = body.keys;
    Vec3 me = body.position();
    Vec3 to = next.center().subtract(me);
    double far = to.horizontalDistance();
    boolean end = at == way.size() - 1;
    boolean wet = body.isInWater();
    float heading = Mouse.yawOf(wet ? upstream(to) : to);
    float off = Mth.wrapDegrees(heading - body.getYRot());
    look(next, heading, far);

    boolean still = body.getDeltaMovement().horizontalDistance() < 0.05;
    // Turns around first instead of walking backwards, unless it's one step
    boolean turns = far > 0.35 && pace != Pace.RUN && !wet;
    if (still && turns && Math.abs(off) > 70 && body.onGround()) return;

    double speed = body.getDeltaMovement().horizontalDistance();
    if (end && body.onGround() && far < speed * 1.2 + 0.05) return;
    keys.walk(off);

    int left = way.size() - at;
    boolean run =
      pace == Pace.RUN || (pace == Pace.NORMAL && (left > 5 || far > 5));
    if (end && far < 2.5) run = false;
    if (next.how() == Move.DROP && next.y() < me.y - 1.5) run = false;
    if (next.how() == Move.LEAP) run = true;
    keys.sprint = run && Math.abs(off) < 40;

    if (wet) {
      swim(next, me.y - next.y());
    } else if (next.how() == Move.CLIMB || body.onClimbable()) {
      keys.jump = next.y() > me.y;
      if (next.how() == Move.CLIMB && next.y() < me.y) keys.letGo();
    } else if (body.onGround()) {
      keys.jump = next.how() == Move.LEAP
        ? edge(to, far)
        : bump(to, far, next) || hop(far, left);
    }
    if (dodge > 0) {
      dodge--;
      keys.jump = wet ? !low(next) : body.onGround();
      if (dodge % 2 == 0) keys.left = !keys.right;
    }
  }

  /** Or the water would carry them off while they dig */
  private void hold(Step step) {
    Vec3 to = step.center().subtract(body.position());
    center(to, 0.25);
    body.keys.jump = to.y > 0.05;
  }

  /** To the middle of the block they're in */
  public void center() {
    Vec3 middle = Vec3.atBottomCenterOf(body.blockPosition());
    center(middle.subtract(body.position()), 0.1);
  }

  private void center(Vec3 to, double slack) {
    if (to.horizontalDistance() <= slack) return;
    body.keys.walk(Mth.wrapDegrees(Mouse.yawOf(to) - body.getYRot()));
  }

  /** Where to swim to end up there, a bit against the current */
  private Vec3 upstream(Vec3 to) {
    double far = to.horizontalDistance();
    Vec3 push = current();
    if (far < 1.0E-3 || push.horizontalDistanceSqr() < 1.0E-4) return to;
    double x = to.x / far;
    double z = to.z / far;
    double with = push.x * x + push.z * z;
    double across = push.horizontalDistanceSqr() - with * with;
    double ahead = with + Math.sqrt(Math.max(0, 1 - across));
    return new Vec3(x * ahead - push.x, 0, z * ahead - push.z);
  }

  /** The water would carry them off if they did nothing */
  public boolean drifts() {
    return current().horizontalDistanceSqr() > 1.0E-4;
  }

  /** How the water around them pushes, 1 is as fast as they swim */
  private Vec3 current() {
    var level = body.serverLevel();
    AABB box = body.getBoundingBox().deflate(0.001);
    Vec3 all = Vec3.ZERO;
    double deep = 0;
    int count = 0;
    // In the same order as the game, the deepest one so far counts for all
    for (int x = Mth.floor(box.minX); x < box.maxX; x++) {
      for (int y = Mth.floor(box.minY); y < box.maxY; y++) {
        for (int z = Mth.floor(box.minZ); z < box.maxZ; z++) {
          BlockPos pos = new BlockPos(x, y, z);
          var water = level.getFluidState(pos);
          double high = y + water.getHeight(level, pos) - box.minY;
          if (!water.is(FluidTags.WATER) || high < 0) continue;
          deep = Math.max(deep, high);
          Vec3 flow = water.getFlow(level, pos);
          all = all.add(deep < 0.4 ? flow.scale(deep) : flow);
          count++;
        }
      }
    }
    return count == 0 ? all : all.scale(PUSH / count);
  }

  /** The ceiling is low, here or where they go next */
  private boolean low(Step next) {
    BlockPos here = body.blockPosition().atY(next.y());
    return (
      !body.terrain.ground(next.pos().above(2)).open() ||
      !body.terrain.ground(here.above(2)).open()
    );
  }

  /**
   * Up or down, and just above the floor where the ceiling is low. Whoever
   * ducks under it is too slow for any current.
   */
  private void swim(Step next, double high) {
    boolean low = low(next);
    body.keys.jump = high < (low ? 0.03 : 0.4);
    // Sneaking on the ground would hold them back at the edge
    body.keys.sneak = high > (low ? 0.15 : 0.9) && !body.onGround();
  }

  /** Eyes go where the feet will be soon, with a look to the side sometimes */
  private void look(Step next, float heading, double far) {
    if (body.mouse.taken()) return;
    if (glance > 0) {
      glance--;
    } else if (
      far > 4 && random.nextFloat() < body.habits.glances() / 20
    ) {
      glance = 8 + random.nextInt(12);
      glanceBy = 15 + 25 * random.nextFloat();
      if (random.nextBoolean()) glanceBy = -glanceBy;
    }
    if (random.nextInt(30) == 0) {
      lowered = body.habits.lowered() + 5 * (random.nextFloat() - 0.4F);
    }
    float pitch = lowered;
    if (next.y() > body.getY() + 0.6) pitch -= 12;
    if (next.y() < body.getY() - 0.6) pitch += 18;
    float slack = body.habits.slack();
    if (next.how() != Move.WALK || far < 1.5) slack = Math.min(slack, 5);
    if (!clear || careful > 0) slack = 2;
    float yaw = glance > 0 ? heading + glanceBy : heading;
    // Too close to tell a direction, no need to spin around for it
    if (far < 0.35) yaw = body.getYRot();
    body.mouse.follow(yaw, pitch, slack);
  }

  /** Something too high to step on is right in front, with room above it */
  private boolean bump(Vec3 to, double far, Step next) {
    if (far < 1.0E-3) return false;
    if (next.y() + next.floor() < body.getY() + 0.55) return false;
    double reach = Math.min(
      far,
      0.25 + 2.5 * body.getDeltaMovement().horizontalDistance()
    );
    double x = (to.x / far) * reach;
    double z = (to.z / far) * reach;
    AABB box = body.getBoundingBox();
    var level = body.serverLevel();
    return (
      !level.noCollision(body, box.move(x, 0.6, z)) &&
      level.noCollision(body, box.move(0, 1.2, 0))
    );
  }

  /** Feet are about to leave the last block before the hole */
  private boolean edge(Vec3 to, double far) {
    return far < 1.75;
  }

  /** Some people jump all the time while they run */
  private boolean hop(double far, int left) {
    return (
      body.isSprinting() &&
      far > 3 &&
      left > 2 &&
      body.getFoodData().getFoodLevel() > 12 &&
      random.nextFloat() < body.habits.hops() / 20
    );
  }

  /** Nobody runs against a wall forever, and jumping there isn't a way up */
  private void watch() {
    Vec3 me = body.position();
    double far = Math.hypot(me.x - lastSeen.x, me.z - lastSeen.z);
    if (far > 0.7 || at > lastAt || body.fallDistance > 1.5) {
      lastSeen = me;
      lastAt = at;
      sinceMoved = 0;
      if (far > 0.7) stuck = 0;
      return;
    }
    // Swimming against the current takes a while
    if (++sinceMoved < (body.isInWater() ? 50 : 25)) return;
    sinceMoved = 0;
    if (stuck == 0) {
      stuck = 1;
      dodge = 8;
    } else {
      again();
    }
  }

  /** Another look, maybe there's a better way from here */
  private void again() {
    bad.addTo(way.get(at).pos().asLong(), 1);
    if (++stuck < 5) {
      search();
    } else {
      stuck = 0;
      giveUp();
    }
  }
}
