package com.nexolith.leftthegame.fake.body;

import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.fake.FakePerson;
import com.nexolith.leftthegame.fake.mind.Eyes;
import com.nexolith.leftthegame.fake.mind.Mind;
import com.nexolith.leftthegame.fake.way.Ground.Kind;
import com.nexolith.leftthegame.fake.way.Legs;
import com.nexolith.leftthegame.fake.way.Terrain;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;

/**
 * A real player, only nobody sits in front of the screen. The game does the
 * rest: hunger, tools, sounds, Tab, death messages.
 */
public final class Body extends ServerPlayer {

  private static final TicketType<UUID> LAND = TicketType.create(
    LeftTheGame.MOD_ID,
    UUID::compareTo
  );
  /** 5x5 chunks around them are awake, a real player has the whole view */
  private static final int LAND_SIZE = 4;

  public final FakePerson person;
  public final Habits habits;
  public final Keys keys = new Keys();
  public final Mouse mouse;
  public final Hands hands;
  public final Bag bag;
  public final Legs legs;
  public final Mind mind;
  public Terrain terrain;

  /** Hits from players arrive a tick later, same as over a connection */
  @Nullable
  Vec3 push;

  /** Set once they want to go or were kicked, see FakePeople */
  @Nullable
  public DisconnectionDetails quitting;

  @Nullable
  private ServerLevel landLevel;

  @Nullable
  private ChunkPos land;

  private int screen;
  private float ahead;
  private float sideways;

  public Body(
    MinecraftServer server,
    ServerLevel level,
    FakePerson person,
    ClientInformation options
  ) {
    super(server, level, person.profile, options);
    this.person = person;
    habits = Habits.of(getUUID());
    terrain = new Terrain(level);
    mouse = new Mouse(this);
    hands = new Hands(this);
    bag = new Bag(this);
    legs = new Legs(this);
    mind = new Mind(this);
    mouse.reset();
  }

  /** The same steps as for anyone who joins, yellow line in chat included */
  public static Body join(MinecraftServer server, FakePerson person) {
    Habits habits = Habits.of(person.profile.getId());
    var options = new ClientInformation(
      "en_us",
      2,
      ChatVisiblity.FULL,
      true,
      0x7F,
      habits.leftHanded() ? HumanoidArm.LEFT : HumanoidArm.RIGHT,
      false,
      true
    );
    Body body = new Body(server, server.overworld(), person, options);
    var cookie = new CommonListenerCookie(
      person.profile,
      person.ping,
      options,
      false,
      ConnectionType.OTHER
    );
    Wire wire = new Wire(body.getRandom().nextInt());
    server.getPlayerList().placeNewPlayer(wire, body, cookie);
    // They play for real, even if you're only building
    body.setGameMode(GameType.SURVIVAL);
    body.mouse.reset();
    return body;
  }

  public void quit(DisconnectionDetails details) {
    quitting = details;
  }

  /** Some window is open: nobody walks or looks around with that */
  public void screen(int ticks) {
    screen = Math.max(screen, ticks);
  }

  public Eyes eyes() {
    return mind.eyes();
  }

  /** In the water, also while the waves lift them out for a moment */
  public boolean afloat() {
    // Somebody on the edge of a muddy bank isn't
    if (onGround()) {
      return isInWater() && terrain.ground(legs.feet()).is(Kind.WATER);
    }
    if (isInWater()) return true;
    BlockPos feet = blockPosition();
    return (
      terrain.ground(feet).is(Kind.WATER) ||
      terrain.ground(feet.below()).is(Kind.WATER)
    );
  }

  @Override
  public void tick() {
    if (!landReady()) return;
    if (push != null) {
      setDeltaMovement(push);
      push = null;
    }
    try {
      play();
    } catch (RuntimeException error) {
      // One of them breaking must never end the world for everyone
      LeftTheGame.LOGGER.error("{} got confused", person.name(), error);
      quit(new DisconnectionDetails(Component.literal("Confused")));
    }
    Vec3 before = position();
    super.tick();
    doTick();
    if (isSleeping()) {
      lieStill();
    } else {
      setKnownMovement(position().subtract(before));
      if (getY() > before.y) resetFallDistance();
    }
  }

  private void play() {
    keys.letGo();
    terrain.refresh();
    bag.tick();
    person.notes.played++;
    if (!isAlive()) return;
    if (isSleeping()) {
      mind.asleep();
      return;
    }
    if (screen > 0) {
      screen--;
      return;
    }
    mind.tick();
    legs.tick();
    hands.tick();
    mouse.tick();
  }

  /** Without this they'd sink into the mattress */
  private void lieStill() {
    getSleepingPos().ifPresent(bed ->
      setPos(bed.getX() + 0.5, bed.getY() + 0.6875, bed.getZ() + 0.5)
    );
    setDeltaMovement(Vec3.ZERO);
  }

  /** What a real game does before it moves its own player */
  @Override
  public void aiStep() {
    setShiftKeyDown(keys.sneak && !isSleeping());
    ahead = keys.ahead();
    sideways = keys.sideways();
    float slowed = 1;
    if (isCrouching() || isVisuallyCrawling()) {
      slowed = (float) getAttributeValue(Attributes.SNEAKING_SPEED);
    }
    if (isUsingItem()) slowed *= 0.2F;
    ahead *= slowed;
    sideways *= slowed;
    sprint();
    if (isInWater() && keys.sneak) goDownInWater();
    if (isInWall() && !isSleeping()) {
      moveTowardsClosestSpace(getX(), getY(0.5), getZ());
    }
    super.aiStep();
  }

  private void sprint() {
    boolean fed = getFoodData().getFoodLevel() > 6 || getAbilities().mayfly;
    boolean wading = isInWater() && !isUnderWater();
    if (isSprinting()) {
      boolean done = ahead <= 0 || !fed;
      if (isSwimming()) {
        if (!isInWater() || (done && !onGround())) setSprinting(false);
      } else if (
        done || wading || (horizontalCollision && !minorHorizontalCollision)
      ) {
        setSprinting(false);
      }
    } else if (
      keys.sprint &&
      ahead >= 0.8F &&
      fed &&
      !wading &&
      !isUsingItem() &&
      !hasEffect(MobEffects.BLINDNESS)
    ) {
      setSprinting(true);
    }
  }

  @Override
  protected void serverAiStep() {
    super.serverAiStep();
    zza = ahead;
    xxa = sideways;
    jumping = keys.jump;
  }

  /** Brushing along a wall doesn't stop anyone from sprinting */
  @Override
  protected boolean isHorizontalCollisionMinor(Vec3 moved) {
    float yaw = getYRot() * Mth.DEG_TO_RAD;
    double x = xxa * Mth.cos(yaw) - zza * Mth.sin(yaw);
    double z = zza * Mth.cos(yaw) + xxa * Mth.sin(yaw);
    double wanted = x * x + z * z;
    double got = moved.horizontalDistanceSqr();
    if (wanted < 1.0E-5 || got < 1.0E-5) return false;
    double same = (x * moved.x + z * moved.z) / Math.sqrt(wanted * got);
    return Math.acos(Math.min(same, 1)) < Math.toRadians(8);
  }

  /** The game leaves this empty for players, it waits for their own word */
  @Override
  protected void checkFallDamage(
    double y,
    boolean onGround,
    BlockState state,
    BlockPos pos
  ) {
    doCheckFallDamage(0, y, 0, onGround);
  }

  @Override
  public void remove(RemovalReason reason) {
    super.remove(reason);
    letLandGo();
  }

  /** Has to come from outside, nobody ticks where nothing is loaded yet */
  public void holdLand() {
    if (isRemoved()) return;
    ChunkPos here = chunkPosition();
    if (landLevel == serverLevel() && here.equals(land)) return;
    if (landLevel != serverLevel()) terrain = new Terrain(serverLevel());
    serverLevel()
      .getChunkSource()
      .addRegionTicket(LAND, here, LAND_SIZE, getUUID(), true);
    letLandGo();
    landLevel = serverLevel();
    land = here;
  }

  private void letLandGo() {
    if (landLevel == null || land == null) return;
    landLevel
      .getChunkSource()
      .removeRegionTicket(LAND, land, LAND_SIZE, getUUID(), true);
    landLevel = null;
    land = null;
  }

  /** Without this they'd fall through land that's still loading */
  private boolean landReady() {
    int x = Mth.floor(getX());
    int z = Mth.floor(getZ());
    var chunks = serverLevel().getChunkSource();
    for (int i = -1; i <= 1; i += 2) {
      for (int j = -1; j <= 1; j += 2) {
        if (chunks.getChunkNow((x + i) >> 4, (z + j) >> 4) == null) {
          return false;
        }
      }
    }
    return true;
  }
}
