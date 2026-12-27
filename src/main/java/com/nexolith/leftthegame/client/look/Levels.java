package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.BitSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.system.MemoryUtil;

/** How much sky light and torch light every block around you gets. Our shaders read it like a map */
final class Levels {

  /** Starts over after this many blocks, so nothing has to move along when you walk */
  private static final int SIZE = 128;
  /** The game only ever uses the first twelve places for pictures. The shaders know this number too */
  private static final int PLACE = 12;
  /** In blocks. Further away from a torch the light level alone is good enough */
  private static final int CLOSE = 4;

  private static final Minecraft MC = Minecraft.getInstance();
  private static final ByteBuffer CELLS = MemoryUtil.memAlloc(4096 * 4);
  /** Which part of the world is in there right now, eight each way */
  private static final long[] HELD = new long[512];
  /** What the shaders were told about it. Sky light is the upper half of a byte, torch light the lower one */
  private static final byte[][] TOLD = new byte[512][4096];
  /** Where something burns close by. Only for the part we're working on */
  private static final BitSet WARM = new BitSet(4096);
  private static int texture;

  static int index(BlockPos pos) {
    return index(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
  }

  private static int index(int x, int y, int z) {
    return (z << 8) | (y << 4) | x;
  }

  /** Forgets everything. The shaders then act as if all of it was under open sky */
  static void clear() {
    Arrays.fill(HELD, Long.MIN_VALUE);
    if (texture == 0) texture = GL11.glGenTextures();
    ByteBuffer nothing = MemoryUtil.memCalloc(SIZE * SIZE * SIZE * 4);
    int before = bind();
    int kind = GL12.GL_TEXTURE_3D;
    GL11.glTexParameteri(kind, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
    GL11.glTexParameteri(kind, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    GL11.glTexParameteri(kind, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
    GL11.glTexParameteri(kind, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
    GL11.glTexParameteri(kind, GL12.GL_TEXTURE_WRAP_R, GL11.GL_REPEAT);
    tidy();
    GL12.glTexImage3D(
      kind,
      0,
      GL11.GL_RGBA8,
      SIZE,
      SIZE,
      SIZE,
      0,
      GL11.GL_RGBA,
      GL11.GL_UNSIGNED_BYTE,
      nothing
    );
    GL13.glActiveTexture(before);
    MemoryUtil.memFree(nothing);
  }

  private static int slot(SectionPos at) {
    return ((at.z() & 7) << 6) | ((at.y() & 7) << 3) | (at.x() & 7);
  }

  static boolean has(SectionPos at) {
    return HELD[slot(at)] == at.asLong();
  }

  /** The light there changed while you were too far away to care */
  static void forget(SectionPos at) {
    if (has(at)) HELD[slot(at)] = Long.MIN_VALUE;
  }

  /** Light may only drop this many levels. Says if some of it still has to get darker than that */
  static boolean put(Piece piece, int most) {
    SectionPos at = piece.at;
    byte[] told = TOLD[slot(at)];
    int drop = has(at) ? most : 15;
    boolean more = false;
    HELD[slot(at)] = at.asLong();
    warm(at);
    var engine = MC.level.getLightEngine();
    var sky = new Stored(engine.getLayerListener(LightLayer.SKY), at);
    var torch = new Stored(engine.getLayerListener(LightLayer.BLOCK), at);
    CELLS.clear();
    for (int i = 0; i < 4096; i++) {
      int x = i & 15;
      int y = (i >> 4) & 15;
      int z = i >> 8;
      boolean solid = piece.solid.get(i);
      int open = solid ? 0 : sky.get(x, y, z);
      int fire = solid ? 0 : torch.get(x, y, z);
      int old = solid ? 0 : told[i];
      int high = Math.max(open, ((old >> 4) & 15) - drop);
      int warm = Math.max(fire, (old & 15) - drop);
      more |= high > open || warm > fire;
      told[i] = (byte) ((high << 4) | warm);
      CELLS.put(cell(high, piece.water.get(i)));
      CELLS.put(cell(warm, WARM.get(i)));
      CELLS.put(cell(fire, piece.running.get(i)));
      int air = solid ? 0 : 255;
      if (piece.shining.get(i)) air ^= piece.flame.get(i) ? 4 : 2;
      CELLS.put((byte) air);
    }
    CELLS.flip();
    int before = bind();
    tidy();
    GL12.glTexSubImage3D(
      GL12.GL_TEXTURE_3D,
      0,
      (at.x() << 4) & (SIZE - 1),
      (at.y() << 4) & (SIZE - 1),
      (at.z() << 4) & (SIZE - 1),
      16,
      16,
      16,
      GL11.GL_RGBA,
      GL11.GL_UNSIGNED_BYTE,
      CELLS
    );
    GL13.glActiveTexture(before);
    return more;
  }

  /** The shaders only know the few closest torches. This tells them where the others are */
  private static void warm(SectionPos at) {
    WARM.clear();
    for (Lamps.Lamp lamp : Land.lamps(at)) {
      if (lamp.color() != Lamps.Color.WARM) continue;
      BlockPos in = lamp.pos().subtract(at.origin());
      for (int x = from(in.getX()); x <= to(in.getX()); x++) {
        for (int y = from(in.getY()); y <= to(in.getY()); y++) {
          for (int z = from(in.getZ()); z <= to(in.getZ()); z++) {
            WARM.set(index(x, y, z));
          }
        }
      }
    }
  }

  private static int from(int lamp) {
    return Math.max(lamp - CLOSE, 0);
  }

  private static int to(int lamp) {
    return Math.min(lamp + CLOSE, 15);
  }

  /** A mark makes it a bit too bright. The shaders can tell, but nobody can see it */
  private static byte cell(int level, boolean marked) {
    return (byte) (marked ? Math.min(level, 14) * 17 + 4 : level * 17);
  }

  /** Puts it where the shaders look for it */
  static void show() {
    GL13.glActiveTexture(bind());
  }

  /** The game doesn't know that we switch places, so always switch back to the one this returns */
  private static int bind() {
    int before = GlStateManager._getActiveTexture();
    GL13.glActiveTexture(GL13.GL_TEXTURE0 + PLACE);
    GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
    return before;
  }

  private static void tidy() {
    GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
    GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
    GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
    GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
  }

  /** The game leaves out parts where every block has the same light as the one above */
  private static final class Stored {

    private final DataLayer layer;
    private final int[] above = new int[256];

    Stored(LayerLightEventListener from, SectionPos at) {
      layer = from.getDataLayerData(at);
      if (layer != null) return;
      var pos = new BlockPos.MutableBlockPos();
      for (int i = 0; i < 256; i++) {
        pos.set(at.minBlockX(), at.minBlockY(), at.minBlockZ());
        pos.move(i & 15, 0, i >> 4);
        above[i] = from.getLightValue(pos);
      }
    }

    int get(int x, int y, int z) {
      return layer == null ? above[(z << 4) | x] : layer.get(x, y, z);
    }
  }
}
