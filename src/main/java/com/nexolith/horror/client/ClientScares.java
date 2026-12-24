package com.nexolith.horror.client;

import com.nexolith.horror.HorrorConfig;
import com.nexolith.horror.network.ScarePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Plays scares for this player only. */
public final class ClientScares {

  public static void play(ScarePayload payload) {
    switch (payload.scare()) {
      case FOOTSTEPS -> footsteps();
      case KNOCK -> knock(payload.pos());
    }
  }

  private static void footsteps() {
    LocalPlayer player = Minecraft.getInstance().player;
    SoundEvent step = player
      .getBlockStateOn()
      .getSoundType(player.level(), player.getOnPos(), player)
      .getStepSound();
    int side = player.getRandom().nextBoolean() ? 2 : -2;
    for (int i = 0; i < 8; i++) {
      sound(step, 0.4F, i * 9, new Vec3(side, -1, 12 - i * 1.3), true);
    }
  }

  private static void knock(BlockPos door) {
    for (int i = 0; i < 3; i++) {
      sound(
        SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR,
        0.3F,
        i * 10,
        door.getCenter(),
        false
      );
    }
  }

  private static void sound(
    SoundEvent sound,
    float volume,
    int delay,
    Vec3 pos,
    boolean relative
  ) {
    volume *= HorrorConfig.SCARE_VOLUME.get().floatValue();
    Minecraft.getInstance()
      .getSoundManager()
      .playDelayed(
        new SimpleSoundInstance(
          sound.getLocation(),
          SoundSource.HOSTILE,
          volume,
          0.8F,
          RandomSource.create(),
          false,
          0,
          SoundInstance.Attenuation.LINEAR,
          pos.x,
          pos.y,
          pos.z,
          relative
        ),
        delay
      );
  }
}
