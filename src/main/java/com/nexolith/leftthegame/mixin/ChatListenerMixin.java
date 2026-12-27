package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.client.multiplayer.chat.ChatTrustLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatListener.class)
abstract class ChatListenerMixin {

  @Shadow
  @Final
  private Minecraft minecraft;

  /** Without the grey "not secure" bar next to everything friends write */
  @ModifyReturnValue(method = "evaluateTrustLevel", at = @At("RETURN"))
  private ChatTrustLevel trust(ChatTrustLevel level) {
    return minecraft.isLocalServer() ? ChatTrustLevel.SECURE : level;
  }
}
