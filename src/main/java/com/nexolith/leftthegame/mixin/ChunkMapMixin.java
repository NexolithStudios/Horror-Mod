package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.nexolith.leftthegame.fake.body.Body;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {

  @Shadow
  @Final
  private Long2ObjectLinkedOpenHashMap<ChunkHolder> pendingUnloads;

  /** Friends don't load the whole view around them, see Body for theirs */
  @ModifyReturnValue(method = "skipPlayer", at = @At("RETURN"))
  private boolean skip(boolean skipped, ServerPlayer player) {
    return skipped || player instanceof Body;
  }

  /**
   * Land that's needed again. The game would go on trying to put it away, and
   * if that happens while the world closes it never does.
   */
  @Inject(
    method = "scheduleUnload",
    at = @At("HEAD"),
    cancellable = true,
    require = 0
  )
  private void stays(long pos, ChunkHolder holder, CallbackInfo info) {
    if (pendingUnloads.get(pos) != holder) info.cancel();
  }
}
