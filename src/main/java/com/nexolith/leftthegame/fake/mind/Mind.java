package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.mind.Act.Result;
import com.nexolith.leftthegame.fake.way.Ground.Kind;
import java.util.ArrayDeque;
import java.util.Deque;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Does one thing at a time, and drops it when something's after them */
public final class Mind {

  private static final int BORED = 12;

  private final Body me;
  private final RandomSource random;
  private final Eyes eyes;
  private final Plan plan;
  public final Talk talk;

  @Nullable
  private Job job;
  @Nullable
  private Act act;
  /** Fighting, running, eating: goes before everything else */
  @Nullable
  private Act urgent;

  private boolean worked = true;
  private boolean did;
  private int rest;
  /** How often something led nowhere since the last thing that did */
  private int idle;
  private final Deque<BlockPos> spots = new ArrayDeque<>();
  private int had;
  private int began;
  /** Had to come up for air in the middle of it */
  private int gasps;
  /** Has a pickaxe */
  private boolean picks;

  /** Ticks since they noticed that something's after them */
  private int noticed;

  /** Hits from someone real, and when the last one was */
  private int hits;
  private int lastHit;
  /** When something hurt them out of nowhere */
  private int startled;

  /** In bed, or on the way there because someone real sleeps */
  private int lying;
  private int late;
  private long refused = -1;

  /** Someone else moves them right now */
  public boolean handsOff;

  public Mind(Body me) {
    this.me = me;
    random = me.getRandom();
    eyes = new Eyes(me);
    plan = new Plan(me);
    talk = new Talk(me);
  }

  public Eyes eyes() {
    return eyes;
  }

  /** Nothing's after them and they stand on their feet */
  public boolean calm() {
    boolean stands = me.isAlive() && me.onGround() && !me.isSleeping();
    return stands && urgent == null;
  }

  /** For the log */
  public String doing() {
    if (urgent instanceof Fight || urgent instanceof Flee) {
      return urgent.getClass().getSimpleName();
    }
    if (urgent != null) return "Busy";
    return job == null ? "Nothing" : job.getClass().getSimpleName();
  }

  /** Runs instead of everything else while they're in bed */
  public void asleep() {
    late = 0;
    talk.forget();
    // Nobody lies there all night if you don't want to sleep
    if (Plan.someoneSleeps(me)) lying = 0;
    if (++lying > 150 + 40 * me.habits.reaction()) {
      me.stopSleepInBed(false, true);
    }
  }

  /** Whether the night has to wait for them */
  public boolean sleepsToo() {
    return me.isSleeping() || (refused != plan.night() && plan.canSleep());
  }

  /** You lie down, so they do as well */
  private void goToBed() {
    if (!Plan.someoneSleeps(me) || !sleepsToo()) {
      // The bed is gone, so nobody has to wait for them any more
      if (late > 0) me.serverLevel().updateSleepingPlayerList();
      late = 0;
      return;
    }
    late++;
    // Tries again after a while if something was in the way
    int start = 15 + 6 * me.habits.reaction();
    if (late % 200 == start && !(job instanceof Sleep)) {
      drop();
      job = new Sleep();
    } else if (late > 800) {
      // Something keeps them, don't wait any longer
      refused = plan.night();
      me.serverLevel().updateSleepingPlayerList();
    }
  }

  public void tick() {
    lying = 0;
    eyes.tick();
    act();
    // Nobody sinks to the bottom while they think
    if (me.isInWater() && !me.legs.moving() && deep()) me.keys.jump = true;
  }

  /** Too deep to just stand there */
  private boolean deep() {
    BlockPos feet = me.blockPosition();
    return (
      me.terrain.ground(feet.above()).is(Kind.WATER) ||
      !me.terrain.ground(feet.below()).is(Kind.FULL)
    );
  }

  private void act() {
    if (handsOff) return;
    goToBed();
    if (react()) return;
    talk.tick();
    // It broke, and nobody goes on with bare hands
    boolean picked = picks;
    picks = me.bag.has(Mine.PICKAXE);
    if (picked && !picks && job != null) {
      drop();
      finish();
    }
    if (act == null) {
      if (job == null) {
        // Nobody takes a break while they swim
        if (me.afloat()) rest = 0;
        settle();
        boolean bored = idle >= BORED && rest == 0;
        job = rest > 0 ? new Rest(rest) : plan.next(bored);
        // After a break they look at it again
        if (bored && job instanceof Rest) idle = BORED / 2;
        did = false;
        began = me.bag.sum();
        gasps = 0;
        worked = true;
      }
      act = job.next(me, worked);
      if (act == null) {
        finish();
        return;
      }
    }
    Result result = act.tick(me);
    if (result == Result.GOING) return;
    act = null;
    me.legs.stop();
    did = true;
    worked = result == Result.DONE;
    boolean before = idle >= BORED;
    if (!job.waits()) count(!worked ? 4 : job.pays() ? 0 : 1);
    // Enough of it, whatever it was
    if (!before && idle >= BORED) finish();
  }

  /** Somewhere new or with something new in the bag, or it was for nothing */
  private void count(int bother) {
    int has = me.bag.sum();
    BlockPos here = me.blockPosition();
    boolean known = spots.stream().anyMatch(it -> it.closerThan(here, 3));
    if (!known) spots.addLast(here);
    if (spots.size() > 9) spots.removeFirst();
    idle = known && has == had ? idle + bother : 0;
    had = has;
  }

  /** Whoever didn't find you after a minute stays where they are */
  private void settle() {
    var notes = me.person.notes;
    if (notes.home != null || notes.played < 1200 || !me.onGround()) return;
    notes.home = me.blockPosition();
  }

  /** Nobody plays without a break, about a third of the time is just nothing */
  private void finish() {
    boolean nothing = !job.waits() && me.bag.sum() == began;
    if (!did || nothing) count(4);
    job = null;
    if (rest > 0) {
      rest = 0;
      return;
    }
    rest = random.nextInt(6) == 0
      ? 100 + random.nextInt(300)
      : 5 + random.nextInt(50);
  }

  private boolean react() {
    if (urgent instanceof Fight fight && fight.losing(me)) urgent = fight.run();
    if (urgent != null) {
      Result result = urgent.tick(me);
      if (result == Result.GOING) return true;
      if (result == Result.FAILED) noticed = -60;
      // First some rest, unless they're in their hole already
      boolean ran = urgent instanceof Flee && me.getHealth() < 8;
      boolean hides = job instanceof Hide hide && hide.inside(me);
      if (ran && !hides && !(job instanceof Recover)) job = null;
      urgent = null;
      me.legs.stop();
    }
    urgent = urgent();
    if (urgent == null) return false;
    drop();
    return true;
  }

  /** Whatever they were doing, they'll look at it again afterwards */
  private void drop() {
    act = null;
    worked = true;
    me.legs.stop();
    if (me.containerMenu != me.inventoryMenu) me.closeContainer();
  }

  @Nullable
  private Act urgent() {
    // What just didn't work won't work right away either
    if (noticed >= 0) {
      BlockPos head = BlockPos.containing(me.getEyePosition());
      // Gravel fell on them, or somebody put a block there
      if (me.isInWall() && !me.terrain.ground(head).open()) return Do.dig(head);
      BlockPos trap = trap();
      if (trap != null) return Do.dig(trap);
    }
    if (me.getAirSupply() < 120 && me.isEyeInFluid(FluidTags.WATER)) {
      // This way is too long to dive, so something else
      if (++gasps > 2) job = null;
      return Do.breathe();
    }
    Mob danger = eyes.danger();
    if (danger == null) {
      noticed = Math.min(noticed + 1, 0);
    } else if (++noticed > me.habits.reaction()) {
      Act act = fightOrRun(danger);
      if (act != null) return act;
    }
    Act answer = answer();
    if (answer == null) answer = whatWasThat();
    return answer != null ? answer : hungry();
  }

  /** Nobody just goes on after something blew up next to them */
  @Nullable
  private Act whatWasThat() {
    if (me.hurtTime == 0 || me.tickCount - startled < 60) return null;
    DamageSource source = me.getLastDamageSource();
    if (source == null) return null;
    Entity who = source.getEntity();
    // They see it, so that's a fight and nothing to look at
    boolean sees = who != null && who.isAlive() && me.hasLineOfSight(who);
    if (sees && who instanceof Mob) return null;
    Vec3 spot = who == null
      ? source.getSourcePosition()
      : who.getEyePosition();
    if (spot == null) return null;
    startled = me.tickCount;
    if (who instanceof Mob) me.legs.avoid(who.blockPosition());
    if (source.is(DamageTypeTags.IS_EXPLOSION)) talk.maybe("close", 0.7F);
    return Do.lookAt(spot, 12 + random.nextInt(20));
  }

  /** Somebody real hit them. Once may have been an accident */
  @Nullable
  private Act answer() {
    if (
      !(me.getLastHurtByMob() instanceof ServerPlayer player) ||
      player instanceof Body ||
      me.getLastHurtByMobTimestamp() == lastHit
    ) {
      return null;
    }
    int now = me.getLastHurtByMobTimestamp();
    hits = now - lastHit > 600 ? 1 : hits + 1;
    lastHit = now;
    talk.maybe(hits > 2 ? "hit_again" : "hit", 0.6F);
    if (hits == 1) return Do.lookAt(player, 15 + random.nextInt(20));
    boolean fights =
      me.habits.fearless() && me.getHealth() > 8 && !player.isCreative();
    return fights
      ? Do.within(100, new Fight(player))
      : Do.within(160, new Flee(player, 24));
  }

  /** Something they're stuck in that's gone quickly. Webs aren't by hand */
  @Nullable
  private BlockPos trap() {
    BlockPos feet = me.blockPosition();
    for (BlockPos pos : new BlockPos[] { feet.above(), feet }) {
      BlockState state = me.terrain.state(pos);
      if (state == null) continue;
      boolean holds =
        state.is(Blocks.COBWEB) ||
        state.is(Blocks.SWEET_BERRY_BUSH) ||
        // They sink into this one until there's ground below
        (state.is(Blocks.POWDER_SNOW) && me.onGround());
      if (!holds) continue;
      float ticks = me.hands.digTicks(
        pos.getX(),
        pos.getY(),
        pos.getZ(),
        state
      );
      return ticks < 500 ? pos : null;
    }
    return null;
  }

  @Nullable
  private Act fightOrRun(Mob danger) {
    double far = danger.distanceTo(me);
    boolean after = danger.getTarget() == me;
    float health = me.getHealth();
    boolean armed = Fight.weapon(me) >= 0;
    float skill = me.habits.skill();
    if (danger instanceof Creeper) {
      if (far > 7) return null;
      // Only people who know how to do it hit those
      boolean dares = armed && skill > 0.55F && health > 12;
      return dares ? new Fight(danger) : new Flee(danger, 14);
    }
    // Arrows and tridents come from far away
    boolean shot = danger == me.getLastHurtByMob();
    if (far > (shot ? 32 : after ? 14 : 6)) return null;
    // What stays down there can't do anything to them, unless it throws
    boolean throwing = shot || (after && danger.isHolding(Items.TRIDENT));
    boolean harmless = danger.isUnderWater() && !me.afloat() && far > 4;
    if (harmless && !throwing) return null;
    float needed = 9 - 5 * skill;
    // Bare hands take forever
    if (!armed) needed += danger instanceof Zombie ? 4 : 7;
    // Nobody gets at it over there, but it gets at them
    boolean close = far < (danger.isUnderWater() ? 4 : 16);
    if (close && health > needed) return new Fight(danger);
    return new Flee(danger, Math.max(20, (float) far + 6));
  }

  @Nullable
  private Act hungry() {
    int food = me.getFoodData().getFoodLevel();
    boolean hurt = me.getHealth() < 14 && food < 19;
    if (food > 14 && !hurt) return null;
    // Nobody can chew and swim against a river
    if (!me.onGround() && me.legs.drifts()) return null;
    // Hardly anything left, so raw meat has to do
    var what = Food.best(me, food <= 6 || me.getHealth() < 7);
    return what == null || !me.canEat(false) ? null : Do.eat(what);
  }
}
