package com.nexolith.leftthegame.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.nexolith.leftthegame.client.look.Film;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** While we draw the world, Fabulous graphics works like Fancy */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {

  @ModifyReturnValue(method = "useShaderTransparency", at = @At("RETURN"))
  private static boolean rest(boolean fabulous) {
    return fabulous && !Film.drawing();
  }
}
