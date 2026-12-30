package com.nexolith.leftthegame.fake;

import com.nexolith.leftthegame.fake.job.Errands;
import com.nexolith.leftthegame.fake.job.Goal;
import com.nexolith.leftthegame.fake.job.Job;
import com.nexolith.leftthegame.fake.job.Sleep;
import com.nexolith.leftthegame.fake.job.Visit;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Decides what they do next */
public final class Life {

  private final FakePlayer me;
  private final RandomSource random;
  /** What they couldn't find around here */
  private final Set<TagKey<Item>> missing = new HashSet<>();
  public Job job;
  private Job before;
  private int pause, anger;
  /** How often they had to dig their way out since they last got somewhere */
  int lost;

  Life(FakePlayer me) {
    this.me = me;
    random = me.getRandom();
    start();
  }

  /** Everyone needs a moment to load in */
  void start() {
    before = null;
    job = Errands.rest(me, 60);
  }

  void tick() {
    if (me.tickCount % 5 == 0) watch();
    // Buried under sand or gravel
    if (
      me.isInWall() && me.hands.mine(BlockPos.containing(me.getEyePosition()))
    ) return;
    if (calm() && (me.person.typing() || eat())) return;
    if (--pause > 0 || job.step().getAsBoolean()) return;
    if (doing("wander") && me.walk.failed == 0) lost = 0;
    me.hands.stop();
    me.setShiftKeyDown(false);
    pause = random.nextInt(5, 30);
    job = before != null ? before : next();
    before = null;
  }

  private boolean doing(String name) {
    return job.name().equals(name);
  }

  private boolean calm() {
    return !doing("fight") && !doing("flee");
  }

  private boolean eat() {
    int food = me.getFoodData().getFoodLevel();
    // They always find something before they starve
    if (food < 7 && me.count(Items.BREAD) == 0) me.getInventory().add(
      new ItemStack(Items.BREAD, 4)
    );
    boolean hungry = food < 14 || me.getHealth() < 12 || me.isUsingItem();
    return hungry && me.hands.eat();
  }

  /** Drops everything for this, and goes on with it afterwards */
  void now(Job urgent) {
    if (before == null && calm()) before = job;
    me.hands.stop();
    job = urgent;
    pause = 0;
  }

  /** Monsters, presents, and friends who want to sleep */
  private void watch() {
    if (doing("flee")) return;
    var enemy = me
      .level()
      .getEntitiesOfClass(
        Mob.class,
        me.getBoundingBox().inflate(12, 6, 12),
        mob ->
          mob instanceof Enemy &&
          mob.getTarget() instanceof Player &&
          me.hasLineOfSight(mob)
      )
      .stream()
      .min(Comparator.comparingDouble(me::distanceToSqr))
      .orElse(null);
    if (enemy != null) {
      boolean creeper = enemy instanceof Creeper;
      if (me.getHealth() < 7 || (creeper && me.distanceTo(enemy) < 7)) now(
        Errands.flee(me, enemy)
      );
      // Nobody stares at a skeleton they can't get to
      else if (
        !creeper && calm() && (me.walk.failed == 0 || me.distanceTo(enemy) < 4)
      ) now(Errands.fight(me, enemy));
      return;
    }
    if (!calm()) return;
    boolean gift = me.walk
      .items()
      .stream()
      .anyMatch(item -> FakePeople.real(item.getOwner()));
    if (gift && !doing("gift")) now(new Job("gift", me.walk::loot));
    boolean late = me
      .serverLevel()
      .getPlayers(FakePeople::real)
      .stream()
      .anyMatch(LivingEntity::isSleeping);
    if (late && !doing("sleep") && me.count(Items.WHITE_BED) > 0) now(sleep());
  }

  private Job next() {
    if (me.walk.failed > 1) {
      Vec3 out = somewhere(me.position(), 8, 20);
      // They're only stuck when they can't even go for a walk
      if (!doing("wander")) return Errands.wander(me, out);
      lost++;
      return Errands.climb(me, out);
    }
    ServerPlayer friend = friend();
    if (friend != null && random.nextInt(me.person.shy) == 0) return visit(
      friend,
      random.nextInt(160, 600)
    );
    if (random.nextInt(6) == 0) return Errands.rest(
      me,
      random.nextInt(40, 200)
    );
    if (
      me.level().isNight() &&
      me.count(Items.WHITE_BED) > 0 &&
      random.nextInt(4) == 0
    ) return sleep();
    if (
      me.getFoodData().getFoodLevel() < 14 && missing.add(ItemTags.MEAT)
    ) return Errands.hunt(me, EntityType.COW, EntityType.PIG, EntityType.SHEEP);
    for (Goal goal : Goal.ALL) {
      if (
        goal.owned(me) || (!goal.paid(me) && missing.contains(goal.from()))
      ) continue;
      Job job = goal.next(me);
      if (job == null) continue;
      if (!goal.paid(me)) missing.add(goal.from());
      return job;
    }
    missing.clear();
    return Errands.wander(
      me,
      somewhere(friend == null ? me.position() : friend.position(), 10, 60)
    );
  }

  private Job sleep() {
    return new Job("sleep", new Sleep(me)::tick);
  }

  private Job visit(ServerPlayer friend, int time) {
    return new Job("visit", new Visit(me, friend, time)::tick);
  }

  /** After they turned up near someone again */
  void visit(ServerPlayer friend) {
    lost = 0;
    now(visit(friend, 600));
    // Whatever they were doing is far away now
    before = null;
  }

  private Vec3 somewhere(Vec3 middle, int near, int far) {
    return Land.somewhere(me.serverLevel(), middle, near, far).orElse(
      me.position()
    );
  }

  private ServerPlayer friend() {
    return (ServerPlayer) me
      .level()
      .getNearestPlayer(me.getX(), me.getY(), me.getZ(), 64, FakePeople::real);
  }

  /** What "then" in chat.json does */
  void asked(String then, ServerPlayer you) {
    switch (then) {
      case "come" -> now(visit(you, 600));
      case "follow" -> now(visit(you, 6000));
      case "give" -> now(Errands.give(me, you));
      case "sleep" -> {
        if (me.count(Items.WHITE_BED) > 0) now(sleep());
      }
      case "stay" -> job = Errands.rest(me, 1200);
      case "leave" -> job = Errands.wander(
        me,
        somewhere(me.position(), 30, 50)
      );
      default -> {
      }
    }
  }

  void hurtBy(LivingEntity enemy) {
    if (!(enemy instanceof ServerPlayer you) || !FakePeople.real(you)) return;
    me.eyes.at(you.getEyePosition());
    if (anger++ % 3 == 0) Chat.say(me.person, "hit", you);
    if (anger > 3 && calm()) now(
      random.nextBoolean() ? Errands.fight(me, you) : Errands.flee(me, you)
    );
  }
}
