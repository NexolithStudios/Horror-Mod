package com.nexolith.leftthegame.fake;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Entry;
import net.minecraft.world.level.GameType;

/** Puts people in the vanilla Tab list, mixed in with real players */
final class TabList {

  private static final EnumSet<Action> JOINING = EnumSet.of(
    Action.ADD_PLAYER,
    Action.UPDATE_GAME_MODE,
    Action.UPDATE_LISTED,
    Action.UPDATE_LATENCY
  );

  static Packet<?> add(List<FakePerson> people) {
    var packet = new ClientboundPlayerInfoUpdatePacket(JOINING, List.of());
    packet.entries = people.stream().map(TabList::entry).toList();
    return packet;
  }

  static Packet<?> remove(FakePerson person) {
    return new ClientboundPlayerInfoRemovePacket(
      List.of(person.profile.getId())
    );
  }

  private static Entry entry(FakePerson person) {
    return new Entry(
      person.profile.getId(),
      person.profile,
      true,
      person.ping,
      GameType.SURVIVAL,
      null,
      null
    );
  }
}
