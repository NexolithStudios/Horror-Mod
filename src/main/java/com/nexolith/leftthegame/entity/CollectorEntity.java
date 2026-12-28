package com.nexolith.leftthegame.entity;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The Collector. For now he only watches, and only the one he's after can see him */
public final class CollectorEntity extends Mob implements GeoEntity {

  private static final RawAnimation STAND = RawAnimation.begin().thenLoop(
    "animation.collector.idle"
  );
  private static final RawAnimation STOOP = RawAnimation.begin().thenLoop(
    "animation.collector.stalk"
  );
  private static final RawAnimation ESCAPE = RawAnimation.begin().thenLoop(
    "animation.collector.seen_escape"
  );
  private final AnimatableInstanceCache cache =
    GeckoLibUtil.createInstanceCache(this);

  /** Where his head is, for the glow around it */
  public Vec3 head = Vec3.ZERO;

  private ServerPlayer prey;
  /** How far away he was when he stopped here */
  private double far;
  private int patience, unseen;
  private Escape escape;

  public CollectorEntity(EntityType<CollectorEntity> type, Level level) {
    super(type, level);
    setNoAi(true);
    setInvulnerable(true);
    setPersistenceRequired();
    noPhysics = true;
    patience = random.nextInt(15, 30);
  }

  void follow(ServerPlayer prey, Vec3 spot) {
    this.prey = prey;
    far = away(spot).length();
    unseen = 0;
    setPos(spot);
    face();
    stoop();
    setOldPosAndRot();
  }

  /** Backs off into the fog, and then he's gone */
  void leave() {
    if (escape == null) escape = new Escape(this, prey);
    if (prey.level() != level()) discard();
  }

  @Override
  public void tick() {
    super.tick();
    if (level().isClientSide()) return;
    boolean alone = prey == null || prey.level() != level();
    if (alone || (escape != null && !escape.tick())) discard();
    if (alone || escape != null) return;
    face();
    Vec3 away = away(position());
    if (tickCount % 20 == 0) stoop();
    double looking = Spots.looking(prey, position());
    if (looking > 0.95 && Spots.sees(prey, position())) patience--;
    if (patience < 0 || away.length() < far * 0.6) leave();
    // Look the other way for a while and he's closer. Walk off and he keeps up
    unseen = looking < 0.2 ? unseen + 1 : 0;
    boolean behind = away.length() > far + 20;
    if (unseen > (behind ? 40 : 160) && unseen % 10 == 0) {
      Spots.find(prey, behind ? far : far * 0.85).ifPresent(spot ->
        follow(prey, spot)
      );
    }
  }

  private Vec3 away(Vec3 spot) {
    return spot.subtract(prey.position()).multiply(1, 0, 1);
  }

  /** Bends down when branches are in the way, to keep his eyes on you */
  private void stoop() {
    boolean high = Spots.clear(prey, position().add(0, 5.4, 0));
    setPose(high ? Pose.STANDING : Pose.CROUCHING);
  }

  private void face() {
    Vec3 to = prey.getEyePosition().subtract(position().add(0, 5, 0));
    float yaw = (float) Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG;
    float pitch = (float) Mth.atan2(-to.y, to.horizontalDistance());
    setYRot(yaw);
    setYHeadRot(yaw);
    setYBodyRot(yaw);
    setXRot(pitch * Mth.RAD_TO_DEG);
  }

  @Override
  public boolean broadcastToPlayer(ServerPlayer player) {
    return player == prey;
  }

  /** Arrows and swords go right through him */
  @Override
  public boolean isPickable() {
    return false;
  }

  @Override
  public void registerControllers(
    AnimatableManager.ControllerRegistrar controllers
  ) {
    controllers.add(
      new AnimationController<>(this, 30, state -> {
        if (!isVisuallyCrawling()) {
          return state.setAndContinue(isCrouching() ? STOOP : STAND);
        }
        state.getController().transitionLength(5);
        return state.setAndContinue(ESCAPE);
      })
    );
  }

  @Override
  public AnimatableInstanceCache getAnimatableInstanceCache() {
    return cache;
  }
}
