package com.nexolith.leftthegame.client.look;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** What color the water has around you. Swamps have their own, and so do haunted forests of other mods */
final class Waters {

  /** The map starts over after this many places, so nothing has to move along when you walk */
  private static final int SIZE = 128;
  /** How wide one of them is, in blocks */
  private static final int WIDE = 8;
  /** The game's color for normal water */
  private static final int NORMAL = 0x3F76E4;

  private static final Minecraft MC = Minecraft.getInstance();
  /** How much more red, green and blue the water has where you are. Normal water has 1 of each */
  private static final float[] HERE = { 1, 1, 1 };
  private static DynamicTexture map;
  private static int row;

  static void tick(boolean arrived) {
    BlockPos here = MC.player.blockPosition();
    int color = BiomeColors.getAverageWaterColor(MC.level, here);
    for (int i = 0; i < 3; i++) {
      HERE[i] += (more(color, i) - HERE[i]) * (arrived ? 1 : 0.02F);
    }
    boolean all = arrived || map == null;
    if (map == null) map = new DynamicTexture(SIZE, SIZE, false);
    // A few lines at a time, so after a second and a half all of it is new
    for (int i = all ? SIZE : 4; i > 0; i--) {
      row = (row + 1) % SIZE;
      draw(row, here);
    }
    map.bind();
    var dots = map.getPixels();
    dots.upload(0, 0, 0, 0, 0, SIZE, SIZE, true, false, false, false);
  }

  private static void draw(int row, BlockPos here) {
    var biomes = MC.level.getBiomeManager();
    int z = closest(row, here.getZ());
    for (int i = 0; i < SIZE; i++) {
      int x = closest(i, here.getX());
      var biome = biomes.getNoiseBiomeAtPosition(x, here.getY(), z).value();
      int color = BiomeColors.WATER_COLOR_RESOLVER.getColor(biome, x, z);
      int dot = 0xFF000000;
      for (int j = 0; j < 3; j++) {
        dot |= Math.round(more(color, j) * 128) << (8 * j);
      }
      map.getPixels().setPixelRGBA(i, row, dot);
    }
  }

  /** Many places share a number. This is the middle of the one next to you, in blocks */
  private static int closest(int number, int here) {
    int first = Math.floorDiv(here, WIDE) - SIZE / 2;
    int place = first + Math.floorMod(number - first, SIZE);
    return place * WIDE + WIDE / 2;
  }

  private static float more(int color, int i) {
    int at = 16 - 8 * i;
    float normal = (NORMAL >> at) & 255;
    return Mth.clamp(((color >> at) & 255) / normal, 0.1F, 1.99F);
  }

  static float[] here() {
    return HERE;
  }

  static DynamicTexture map() {
    return map;
  }
}
