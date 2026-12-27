package com.nexolith.leftthegame.fake.body;

import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.Vec3;

/** Where the server talks to this player, though there's no game to hear it */
public final class Ears extends ServerGamePacketListenerImpl {

  public Ears(
    MinecraftServer server,
    Connection wire,
    Body body,
    CommonListenerCookie cookie
  ) {
    super(server, wire, body, cookie);
  }

  @Override
  public void send(Packet<?> packet) {
    send(packet, null);
  }

  /** Being hit by a player only arrives here, their body doesn't feel it */
  @Override
  public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
    if (
      player.hurtMarked &&
      packet instanceof ClientboundSetEntityMotionPacket push &&
      push.getId() == player.getId() &&
      player instanceof Body body
    ) {
      body.push = new Vec3(push.getXa(), push.getYa(), push.getZa());
    }
  }

  /** What Tab shows as bars, moving a little like any real connection */
  @Override
  public int latency() {
    if (!(player instanceof Body body)) return super.latency();
    int ping = body.person.ping;
    return ping + body.getRandom().nextInt(ping / 6 + 1);
  }

  @Override
  public void teleport(
    double x,
    double y,
    double z,
    float yaw,
    float pitch
  ) {
    super.teleport(x, y, z, yaw, pitch);
    if (player.isChangingDimension()) player.hasChangedDimension();
  }

  @Override
  public void teleport(
    double x,
    double y,
    double z,
    float yaw,
    float pitch,
    Set<RelativeMovement> relative
  ) {
    super.teleport(x, y, z, yaw, pitch, relative);
    if (player instanceof Body body) body.legs.moved();
  }

  /** Kicked, or the world closes */
  @Override
  public void disconnect(DisconnectionDetails details) {
    if (player instanceof Body body) body.quit(details);
  }

  @Override
  public void tick() {}
}
