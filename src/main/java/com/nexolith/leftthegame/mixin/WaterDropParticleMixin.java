package com.nexolith.leftthegame.mixin;

import com.nexolith.leftthegame.client.look.Sky;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.particle.WaterDropParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import org.spongepowered.asm.mixin.Mixin;

/** The game's drops are bright blue, which looks wrong next to grey rain */
@Mixin(WaterDropParticle.class)
abstract class WaterDropParticleMixin extends TextureSheetParticle {

  private WaterDropParticleMixin(
    ClientLevel level,
    double x,
    double y,
    double z
  ) {
    super(level, x, y, z);
  }

  /** The game also has white dots with the same shape, and those can be any color */
  @Override
  public void pickSprite(SpriteSet drops) {
    super.pickSprite(drops);
    // Drops from other mods stay as they are, they could be blood
    boolean blue = sprite.contents().name().getPath().startsWith("splash_");
    if (!blue || !Sky.ours()) return;
    var atlas = (TextureAtlas) Minecraft.getInstance()
      .getTextureManager()
      .getTexture(TextureAtlas.LOCATION_PARTICLES);
    String white = "generic_" + random.nextInt(3);
    setSprite(atlas.getSprite(ResourceLocation.withDefaultNamespace(white)));
    setColor(0.65F, 0.72F, 0.75F);
    // Rain already makes rings on water. The splashes of boats and fish are a kind of their own
    BlockPos below = BlockPos.containing(x, y - 0.1, z);
    boolean rain = (Class<?>) getClass() == WaterDropParticle.class;
    if (rain && level.getFluidState(below).is(FluidTags.WATER)) {
      quadSize = 0;
      remove();
    }
  }
}
