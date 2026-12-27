package com.nexolith.leftthegame.fake.body;

import io.netty.channel.embedded.EmbeddedChannel;
import javax.annotation.Nullable;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/** The cable to nobody, whatever goes in is gone */
final class Wire extends Connection {

  private final String address;

  Wire(int number) {
    super(PacketFlow.SERVERBOUND);
    // Other mods look things up on the channel, so there has to be one
    new EmbeddedChannel(this);
    address = "local:E:" + String.format("%08x", number);
  }

  /** Looks like yours in the log */
  @Override
  public String getLoggableAddress(boolean logIps) {
    return address;
  }

  @Override
  public <T extends PacketListener> void setupInboundProtocol(
    ProtocolInfo<T> protocol,
    T listener
  ) {}

  @Override
  public void setupOutboundProtocol(ProtocolInfo<?> protocol) {}

  @Override
  public void send(
    Packet<?> packet,
    @Nullable PacketSendListener listener,
    boolean flush
  ) {}

  @Override
  public void flushChannel() {}

  @Override
  public void tick() {}

  @Override
  public void disconnect(DisconnectionDetails details) {}

  @Override
  public void handleDisconnection() {}

  @Override
  public void setReadOnly() {}
}
