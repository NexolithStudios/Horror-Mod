package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.nexolith.leftthegame.LeftTheGame;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Our own simple copy of the land around you. Things behind you throw shadows too,
 * and the game doesn't keep those around (with Sodium it keeps nothing at all)
 */
public final class Land {

  /** In pieces. Up close there's all of it, further away only what the sky can see */
  private static final int NEAR = 4;
  static final int FAR = 9;
  /** How many other threads may build at once, and how many finished ones a frame can take */
  private static final int BUSY = 10,
    PER_FRAME = 8;
  /** Walls keep their old light until the game has redrawn them, so ours may only drop this far at once */
  private static final int DROP = 2;
  /** In milliseconds. After looking at them for that long they surely have been redrawn */
  private static final int REDRAWN = 250;

  private static final Minecraft MC = Minecraft.getInstance();
  private static final Long2ObjectMap<Piece> PIECES =
    new Long2ObjectOpenHashMap<>();
  /** Something in there changed since. Torch light alone needs a lot less work */
  private static final LongSet STALE = new LongOpenHashSet();
  private static final LongSet DIM = new LongOpenHashSet();
  /** Where it still has to get darker, and when */
  private static final Long2LongMap LATER = new Long2LongOpenHashMap();
  private static final LongSet BUILDING = new LongOpenHashSet();
  private static final LongLinkedOpenHashSet WANTED =
    new LongLinkedOpenHashSet();
  private static final Queue<Piece> DONE = new ConcurrentLinkedQueue<>();
  /** The lowest piece in each chunk that the sky can see */
  private static final Long2IntMap FLOORS = new Long2IntOpenHashMap();
  /** Every chunk in reach, closest first */
  private static final List<ChunkPos> AROUND = new ArrayList<>();

  /** What got new faces this frame, for the lamps next to it */
  static final List<SectionPos> CHANGED = new ArrayList<>();
  private static ClientLevel level;
  private static SectionPos here;
  private static int scanned;

  static {
    for (int x = -FAR; x <= FAR; x++) {
      for (int z = -FAR; z <= FAR; z++) AROUND.add(new ChunkPos(x, z));
    }
    AROUND.sort(Comparator.comparingInt(c -> c.x * c.x + c.z * c.z));
  }

  /** A block changed. Its neighbors might show a new face now */
  public static void changed(BlockPos pos) {
    if (level == null) return;
    changed(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
    for (int i = -1; i <= 1; i += 2) {
      changed((pos.getX() + i) >> 4, pos.getY() >> 4, pos.getZ() >> 4);
      changed(pos.getX() >> 4, (pos.getY() + i) >> 4, pos.getZ() >> 4);
      changed(pos.getX() >> 4, pos.getY() >> 4, (pos.getZ() + i) >> 4);
    }
  }

  public static void changed(int x, int y, int z) {
    if (level == null) return;
    long key = SectionPos.asLong(x, y, z);
    if (known(key)) STALE.add(key);
    FLOORS.remove(ChunkPos.asLong(x, z));
  }

  public static void dimmed(SectionPos at) {
    if (level == null) return;
    // Loading chunks brings thousands of these, and a new torch next to you can't wait for them
    if (near(at)) DIM.add(at.asLong());
    else Levels.forget(at);
  }

  /** The game draws all of its own land again, maybe with other textures */
  public static void redo() {
    STALE.addAll(PIECES.keySet());
    STALE.addAll(BUILDING);
  }

  static void clear() {
    level = null;
    // Nobody needs what the other threads have finished since
    while (!DONE.isEmpty()) finish(DONE.poll());
    PIECES.values().forEach(Piece::close);
    PIECES.clear();
    STALE.clear();
    DIM.clear();
    LATER.clear();
    WANTED.clear();
    FLOORS.clear();
  }

  /** Once a frame. Takes in what's finished and hands out new work */
  static void update() {
    SectionPos now = SectionPos.of(BlockPos.containing(Frame.camera));
    boolean far = here != null && here.distManhattan(now) > 6;
    if (level != MC.level || far) {
      clear();
      Levels.clear();
      level = MC.level;
    }
    here = now;
    CHANGED.clear();
    for (int i = 0; i < PER_FRAME && !DONE.isEmpty(); i++) finish(DONE.poll());
    light();
    // Yours goes on even while time stands still
    int tick = MC.player.tickCount;
    if (tick != scanned) scan();
    scanned = tick;
    while (BUILDING.size() < BUSY && !WANTED.isEmpty()) {
      start(SectionPos.of(WANTED.removeFirstLong()));
    }
  }

  private static void light() {
    var dim = DIM.iterator();
    for (int i = 0; i < PER_FRAME && dim.hasNext(); i++) {
      gently(dim.nextLong());
      dim.remove();
    }
    int left = PER_FRAME;
    long now = Util.getMillis();
    var all = LATER.long2LongEntrySet().iterator();
    while (left > 0 && all.hasNext()) {
      var next = all.next();
      long key = next.getLongKey();
      // Behind you the game doesn't redraw anything before you turn around
      if (!seen(SectionPos.of(key))) next.setValue(now + REDRAWN);
      if (next.getLongValue() > now) continue;
      all.remove();
      light(key, 15);
      left--;
    }
  }

  private static void gently(long key) {
    light(key, LATER.containsKey(key) ? 0 : DROP);
  }

  private static void light(long key, int drop) {
    Piece piece = PIECES.get(key);
    if (piece == null || !piece.near || !near(piece.at)) {
      Levels.forget(SectionPos.of(key));
    } else if (Levels.put(piece, drop)) {
      LATER.put(key, Util.getMillis() + REDRAWN);
    }
  }

  private static boolean seen(SectionPos at) {
    float x = (float) (at.minBlockX() - Frame.camera.x);
    float y = (float) (at.minBlockY() - Frame.camera.y);
    float z = (float) (at.minBlockZ() - Frame.camera.z);
    return Frame.VIEW.testAab(x, y, z, x + 16, y + 16, z + 16);
  }

  private static void finish(Piece piece) {
    long key = piece.at.asLong();
    BUILDING.remove(key);
    piece.upload();
    // You might have left while it was still being built
    if (!piece.isIn(level) || !reach(piece.at)) {
      piece.close();
      return;
    }
    Piece old = PIECES.put(key, piece);
    if (old != null) old.close();
    if (!near(piece.at) || !piece.near) return;
    gently(key);
    CHANGED.add(piece.at);
    // A new torch also shines on the pieces next to this one
    var before = old == null ? List.of() : old.lamps;
    if (before.equals(piece.lamps)) return;
    SectionPos.cube(piece.at, 1).forEach(Land::dimmed);
  }

  /** The ones right behind the edge shine in here too */
  static List<Lamps.Lamp> lamps(SectionPos at) {
    return SectionPos.cube(at, 1)
      .map(next -> PIECES.get(next.asLong()))
      .filter(Objects::nonNull)
      .flatMap(piece -> piece.lamps.stream())
      .toList();
  }

  private static void start(SectionPos at) {
    long key = at.asLong();
    STALE.remove(key);
    BUILDING.add(key);
    Piece piece = new Piece(level, at, near(at));
    CompletableFuture.runAsync(piece::build, Util.backgroundExecutor())
      .exceptionally(error -> {
        LeftTheGame.LOGGER.error("No shadows from {}", at, error);
        return null;
      })
      .thenRun(() -> DONE.add(piece));
  }

  /** Looks through everything in reach for pieces that are missing or old, closest first */
  private static void scan() {
    WANTED.clear();
    PIECES.values().removeIf(piece -> {
      if (reach(piece.at)) return false;
      piece.close();
      return true;
    });
    for (ChunkPos offset : AROUND) {
      int x = here.x() + offset.x;
      int z = here.z() + offset.z;
      LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
      if (chunk == null) continue;
      int top = chunk.getHighestFilledSectionIndex();
      int high = level.getSectionYFromSectionIndex(top);
      if (top >= 0) want(x, z, floor(chunk), high);
      boolean near = near(SectionPos.of(x, here.y(), z));
      if (near) want(x, z, here.y() - NEAR, here.y() + NEAR - 1);
    }
    // A tower that's gone isn't below the highest block anymore, but its shadow has to go too
    STALE.removeIf((long key) -> !known(key));
    STALE.forEach((long key) -> {
      if (!BUILDING.contains(key)) WANTED.add(key);
    });
  }

  private static boolean known(long key) {
    return PIECES.containsKey(key) || BUILDING.contains(key);
  }

  private static void want(int x, int z, int from, int to) {
    for (int y = from; y <= to; y++) {
      long key = SectionPos.asLong(x, y, z);
      if (BUILDING.contains(key)) continue;
      Piece piece = PIECES.get(key);
      SectionPos at = SectionPos.of(x, y, z);
      boolean near = near(at);
      boolean good = piece != null && (piece.near || !near);
      if (!good || STALE.contains(key)) WANTED.add(key);
      // You walked away and came back, and something else took its place
      else if (near && !Levels.has(at)) DIM.add(key);
    }
  }

  private static int floor(LevelChunk chunk) {
    long key = chunk.getPos().toLong();
    if (FLOORS.containsKey(key)) return FLOORS.get(key);
    int lowest = Integer.MAX_VALUE;
    var type = Heightmap.Types.MOTION_BLOCKING;
    for (int i = 0; i < 256; i++) {
      lowest = Math.min(lowest, chunk.getHeight(type, i & 15, i >> 4));
    }
    int floor = Math.max((lowest >> 4) - 1, level.getMinSection());
    FLOORS.put(key, floor);
    return floor;
  }

  private static boolean near(SectionPos at) {
    return (
      within(at.x() - here.x(), NEAR) &&
      within(at.y() - here.y(), NEAR) &&
      within(at.z() - here.z(), NEAR)
    );
  }

  private static boolean within(int distance, int reach) {
    return distance >= -reach && distance < reach;
  }

  /** One further than we build, so walking back and forth doesn't cost anything */
  private static boolean reach(SectionPos at) {
    int x = Math.abs(at.x() - here.x());
    int z = Math.abs(at.z() - here.z());
    return Math.max(x, z) <= FAR + 1;
  }

  static Collection<Piece> pieces() {
    return PIECES.values();
  }

  /** Lamps also need the faces in the dark, the sun and the moon don't */
  static void draw(
    ShaderInstance shader,
    Piece piece,
    Vec3 from,
    boolean dark
  ) {
    SectionPos at = piece.at;
    Uniform offset = shader.CHUNK_OFFSET;
    offset.set(
      (float) (at.minBlockX() - from.x),
      (float) (at.minBlockY() - from.y),
      (float) (at.minBlockZ() - from.z)
    );
    offset.upload();
    draw(piece.open);
    if (dark) draw(piece.dark);
  }

  private static void draw(VertexBuffer faces) {
    if (faces == null) return;
    faces.bind();
    faces.draw();
  }
}
