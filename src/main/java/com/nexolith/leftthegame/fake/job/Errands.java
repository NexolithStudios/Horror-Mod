package com.nexolith.leftthegame.fake.job;

import com.nexolith.leftthegame.fake.Chat;
import com.nexolith.leftthegame.fake.FakePlayer;
import com.nexolith.leftthegame.fake.Land;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The small jobs */
public final class Errands {

  public static Job wander(FakePlayer me, Vec3 there) {
    return new Job("wander", () -> me.walk.to(there, 2));
  }

  /** Stands around and looks at things */
  public static Job rest(FakePlayer me, int time) {
    int end = me.tickCount + time;
    return new Job("rest", () -> {
      if (me.getRandom().nextInt(60) == 0) me.eyes.around();
      return me.tickCount < end;
    });
  }

  /** Runs after it and hits it until it's dead. Players stop when one of them has had enough */
  public static Job fight(FakePlayer me, LivingEntity enemy) {
    boolean player = enemy instanceof Player;
    int end = me.tickCount + (player ? 200 : 600);
    return new Job("fight", () -> {
      if (
        enemy == null ||
        !enemy.isAlive() ||
        me.tickCount > end ||
        (player && enemy.getHealth() < 8)
      ) return me.walk.loot();
      double away = me.distanceTo(enemy);
      if (
        away > 2 && !me.walk.to(enemy.position(), 1.5) && away > 4
      ) return false;
      if (me.hands.busy()) return true;
      // Too close to swing properly
      if (away < 1.2) me.zza = -1;
      me.hands.hit(enemy);
      return true;
    });
  }

  /** The closest one, as long as it's nobody's */
  public static Job hunt(FakePlayer me, EntityType<?>... animals) {
    var kinds = List.of(animals);
    var wild = me
      .level()
      .getEntitiesOfClass(
        Animal.class,
        me.getBoundingBox().inflate(32, 8, 32),
        animal -> kinds.contains(animal.getType()) && !animal.hasCustomName()
      );
    wild.sort(Comparator.comparingDouble(me::distanceToSqr));
    return fight(
      me,
      wild
        .stream()
        .filter(animal -> Land.wild(me.serverLevel(), animal.blockPosition()))
        .findFirst()
        .orElse(null)
    );
  }

  public static Job flee(FakePlayer me, Entity from) {
    Vec3 away = me
      .position()
      .subtract(from.position())
      .multiply(1, 0, 1)
      .normalize();
    Vec3 there = Land.somewhere(
      me.serverLevel(),
      me.position().add(away.scale(14)),
      0,
      8
    ).orElse(me.position());
    return new Job(
      "flee",
      () -> me.distanceTo(from) < 16 && me.walk.to(there, 2)
    );
  }

  /** Digs a way out when there isn't one */
  public static Job climb(FakePlayer me, Vec3 there) {
    Tunnel tunnel = new Tunnel(me);
    int end = me.tickCount + 2400;
    return new Job(
      "climb",
      () ->
        me.tickCount < end &&
        !me.position().closerThan(there, 3) &&
        tunnel.to(BlockPos.containing(there))
    );
  }

  /** Walks up to someone and throws them some food */
  public static Job give(FakePlayer me, ServerPlayer friend) {
    return new Job("give", () -> {
      if (
        me.distanceTo(friend) > 4 && me.walk.to(friend.position(), 3)
      ) return true;
      me.eyes.at(friend.getEyePosition());
      if (!me.eyes.there()) return true;
      ItemStack food = me.hands.hold(me.hands::nutrition);
      if (me.hands.nutrition(food) > 0) me.drop(food.split(2), true);
      else Chat.say(me.person, "empty", friend);
      me.swing(InteractionHand.MAIN_HAND);
      return false;
    });
  }
}
