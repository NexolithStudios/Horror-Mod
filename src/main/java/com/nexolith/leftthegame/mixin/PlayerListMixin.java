package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.authlib.GameProfile;
import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.body.Ears;
import java.util.List;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets friends join and respawn the same way as everyone else */
@Mixin(PlayerList.class)
abstract class PlayerListMixin {

  @Shadow
  @Final
  private List<ServerPlayer> players;

  @WrapOperation(
    method = "placeNewPlayer",
    at = @At(
      value = "NEW",
      target = "net/minecraft/server/network/ServerGamePacketListenerImpl"
    )
  )
  private ServerGamePacketListenerImpl listen(
    MinecraftServer server,
    Connection connection,
    ServerPlayer player,
    CommonListenerCookie cookie,
    Operation<ServerGamePacketListenerImpl> original
  ) {
    return player instanceof Body body
      ? new Ears(server, connection, body, cookie)
      : original.call(server, connection, player, cookie);
  }

  /** Friends don't take a seat away from anyone real */
  @ModifyExpressionValue(
    method = "canPlayerLogin",
    at = @At(value = "INVOKE", target = "Ljava/util/List;size()I")
  )
  private int seats(int taken) {
    for (ServerPlayer player : players) if (player instanceof Body) taken--;
    return taken;
  }

  /** Out of bed first, or it stays taken forever once the world closes */
  @Inject(method = "remove", at = @At("HEAD"))
  private void getUp(ServerPlayer player, CallbackInfo info) {
    if (player instanceof Body && !player.hasDisconnected()) {
      player.disconnect();
    }
  }

  /** Their id is made up, the real owner of the name keeps theirs */
  @WrapWithCondition(
    method = "placeNewPlayer",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/server/players/GameProfileCache;" +
        "add(Lcom/mojang/authlib/GameProfile;)V"
    )
  )
  private boolean writeDown(
    GameProfileCache cache,
    GameProfile profile,
    @Local(argsOnly = true) ServerPlayer player
  ) {
    return !(player instanceof Body);
  }

  @WrapOperation(
    method = "respawn",
    at = @At(value = "NEW", target = "net/minecraft/server/level/ServerPlayer")
  )
  private ServerPlayer respawn(
    MinecraftServer server,
    ServerLevel level,
    GameProfile profile,
    ClientInformation options,
    Operation<ServerPlayer> original,
    @Local(argsOnly = true) ServerPlayer old
  ) {
    return old instanceof Body body
      ? new Body(server, level, body.person, options)
      : original.call(server, level, profile, options);
  }
}
