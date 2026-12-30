package com.nexolith.leftthegame.fake;

import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/** Their body. A real player to the game, only that nobody's at the keyboard */
public final class FakePlayer extends ServerPlayer {

  public final FakePerson person;
  public final Eyes eyes = new Eyes(this);
  public final Hands hands = new Hands(this);
  public final Walk walk = new Walk(this);
  public final Life life = new Life(this);
  /** From the last hit */
  private Vec3 push;

  private FakePlayer(MinecraftServer server, FakePerson person) {
    super(
      server,
      server.overworld(),
      person.profile,
      new ClientInformation(
        "en_us",
        2,
        ChatVisiblity.FULL,
        true,
        127,
        HumanoidArm.RIGHT,
        false,
        true
      )
    );
    this.person = person;
    person.body = this;
    new Internet(this);
  }

  /** What the server does when someone connects, without everything it sends them */
  static void join(MinecraftServer server, FakePerson person) {
    FakePlayer me = new FakePlayer(server, person);
    var list = server.getPlayerList();
    // Where they were and what they had last time
    list.load(me);
    list.players.add(me);
    list.playersByUUID.put(me.getUUID(), me);
    list.broadcastAll(
      ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(me))
    );
    server.overworld().addNewPlayer(me);
    me.initInventoryMenu();
    EventHooks.firePlayerLoggedIn(me);
  }

  @Override
  public void tick() {
    if (push != null) setDeltaMovement(push);
    push = null;
    xxa = zza = 0;
    jumping = isInWater();
    if (isAlive() && !isSleeping()) {
      eyes.tick();
      walk.tick();
      life.tick();
    }
    super.tick();
    doTick();
    if (tickCount % 10 == 0) serverLevel().getChunkSource().move(this);
  }

  /** Same as clicking Respawn */
  @Override
  public void respawn() {
    DimensionTransition spawn = findRespawnPositionAndUseSpawnBlock(
      false,
      DimensionTransition.DO_NOTHING
    );
    remove(Entity.RemovalReason.KILLED);
    revive();
    deathTime = 0;
    setHealth(getMaxHealth());
    foodData = new FoodData();
    removeAllEffects();
    setDeltaMovement(Vec3.ZERO);
    moveTo(spawn.pos().x, spawn.pos().y, spawn.pos().z);
    serverLevel().addRespawnedPlayer(this);
    life.start();
  }

  @Override
  public void die(DamageSource source) {
    super.die(source);
    person.waits = random.nextInt(40, 120);
  }

  @Override
  public boolean canUsePortal(boolean allowPassengers) {
    return false;
  }

  public int count(TagKey<Item> kind) {
    return getInventory().clearOrCountMatchingItems(
      stack -> stack.is(kind),
      0,
      inventoryMenu.getCraftSlots()
    );
  }

  public int count(Item item) {
    return getInventory().countItem(item);
  }

  /** What they dug up or killed, and what someone throws at them. A stack of each is enough */
  boolean wants(ItemEntity item) {
    Entity owner = item.getOwner();
    boolean gift = owner instanceof ServerPlayer && distanceTo(item) < 4;
    return (owner == this || gift) && count(item.getItem().getItem()) < 64;
  }

  /** Monsters hurt them less, so they don't die all the time */
  @Override
  public boolean hurt(DamageSource source, float amount) {
    boolean player = source.getEntity() instanceof ServerPlayer;
    boolean hurt = super.hurt(source, player ? amount : amount / 2);
    if (hurt && source.getEntity() instanceof LivingEntity enemy) life.hurtBy(
      enemy
    );
    return hurt;
  }

  /** Nobody's on the other end, so nothing gets sent */
  private static final class Internet extends ServerGamePacketListenerImpl {

    private Internet(FakePlayer me) {
      super(
        me.server,
        new Connection(PacketFlow.SERVERBOUND),
        me,
        new CommonListenerCookie(
          me.getGameProfile(),
          me.person.ping,
          me.clientInformation(),
          false
        )
      );
      new EmbeddedChannel(getConnection());
    }

    /** When you hit someone, the server only tells their game to move them back */
    @Override
    public void send(Packet<?> packet, PacketSendListener listener) {
      if (
        packet instanceof ClientboundSetEntityMotionPacket hit &&
        hit.getId() == player.getId()
      ) {
        ((FakePlayer) player).push = player.getDeltaMovement();
      }
    }

    /** Kicked or banned */
    @Override
    public void disconnect(DisconnectionDetails details) {
      if (server.isRunning()) FakePeople.leave(
        server,
        ((FakePlayer) player).person
      );
    }
  }
}
