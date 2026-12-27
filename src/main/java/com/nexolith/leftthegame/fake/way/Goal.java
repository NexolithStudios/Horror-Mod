package com.nexolith.leftthegame.fake.way;

import com.nexolith.leftthegame.fake.way.Ground.Kind;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Where someone wants to end up */
public interface Goal {
  boolean reached(int x, int y, int z);

  /** About how many ticks are left from here */
  float left(int x, int y, int z);

  /** Getting closer isn't worth anything, it has to be exactly there */
  default boolean strict() {
    return false;
  }

  /** Places to look at before they make do with half a way */
  default int most() {
    return 9000;
  }

  default boolean reached(BlockPos pos) {
    return reached(pos.getX(), pos.getY(), pos.getZ());
  }

  static Goal at(BlockPos pos) {
    return new Near(pos.immutable(), 0);
  }

  /** The block next to them or not at all */
  static Goal step(BlockPos pos) {
    return new Next(pos.immutable());
  }

  static Goal near(BlockPos pos, float distance) {
    return new Near(pos.immutable(), distance);
  }

  /** Anywhere this block is in reach, but not on top of it */
  static Goal reach(BlockPos block, Terrain terrain) {
    boolean wet = false;
    for (Direction side : Direction.values()) {
      wet |= terrain.ground(block.relative(side)).is(Kind.WATER);
    }
    return new Reach(block.immutable(), terrain, wet);
  }

  /** Out of the ground, wherever that is */
  static Goal outside(Terrain terrain) {
    return new Outside(terrain);
  }

  /** Where there's air to breathe */
  static Goal air(Terrain terrain) {
    return new Air(terrain);
  }

  /** Out of the water */
  static Goal shore(Terrain terrain) {
    return new Shore(terrain);
  }

  static Goal away(BlockPos from, float distance, Terrain terrain) {
    return new Away(from.immutable(), distance, List.of(), false, terrain);
  }

  /** Not past any of these. Dry means not through any water */
  static Goal escape(
    BlockPos from,
    float distance,
    List<Keep> others,
    boolean dry,
    Terrain terrain
  ) {
    return new Away(from.immutable(), distance, others, dry, terrain);
  }

  /** Out of the water, but not where something else swims */
  static Goal ashore(BlockPos from, Terrain terrain) {
    return new Ashore(from.immutable(), new Shore(terrain));
  }

  /** Somewhere on land where this eye can't see them */
  static Goal hidden(Vec3 eye, Terrain terrain) {
    return new Hidden(eye, terrain);
  }

  /** Just get this deep or this high */
  static Goal level(int y) {
    return new Level(y);
  }

  record Near(BlockPos pos, float distance) implements Goal {
    @Override
    public boolean reached(int x, int y, int z) {
      return pos.distToLowCornerSqr(x, y, z) <= distance * distance;
    }

    @Override
    public float left(int x, int y, int z) {
      float all = ticks(x - pos.getX(), y - pos.getY(), z - pos.getZ());
      return Math.max(0, all - distance * Finder.WALK);
    }
  }

  record Next(BlockPos pos) implements Goal {
    @Override
    public boolean reached(int x, int y, int z) {
      return x == pos.getX() && y == pos.getY() && z == pos.getZ();
    }

    /** No detours, one step is all it takes */
    @Override
    public float left(int x, int y, int z) {
      int dx = x - pos.getX();
      int dy = y - pos.getY();
      int dz = z - pos.getZ();
      boolean far = Math.abs(dx) > 1 || Math.abs(dz) > 1 || Math.abs(dy) > 1;
      return far ? Finder.NO : ticks(dx, dy, dz);
    }

    @Override
    public boolean strict() {
      return true;
    }
  }

  /** Only blocks in the water get dug while swimming */
  record Reach(BlockPos block, Terrain terrain, boolean wet) implements Goal {
    @Override
    public boolean reached(int x, int y, int z) {
      int dx = x - block.getX();
      int dz = z - block.getZ();
      if (dx == 0 && dz == 0 && y >= block.getY() - 1) return false;
      double dy = y + 1.62 - (block.getY() + 0.5);
      if (dx * dx + dy * dy + dz * dz > 14) return false;
      return wet || !swims(x, y, z);
    }

    /** Everything takes five times as long there */
    private boolean swims(int x, int y, int z) {
      if (!terrain.ground(x, y, z).is(Kind.WATER)) return false;
      return (
        terrain.ground(x, y + 1, z).is(Kind.WATER) ||
        !terrain.ground(x, y - 1, z).is(Kind.FULL)
      );
    }

    @Override
    public float left(int x, int y, int z) {
      int dy = y - block.getY();
      int high = dy > 0 ? Math.max(0, dy - 1) : Math.min(0, dy + 4);
      float all = ticks(x - block.getX(), high, z - block.getZ());
      return Math.max(0, all - 2.5F * Finder.WALK);
    }
  }

  record Outside(Terrain terrain) implements Goal {
    private int below(int x, int y, int z) {
      return terrain.loaded(x, z) ? terrain.surface(x, z) - y : 64;
    }

    @Override
    public boolean reached(int x, int y, int z) {
      return below(x, y, z) <= 0;
    }

    /** Counts like digging up, or they'd look through every cave first */
    @Override
    public float left(int x, int y, int z) {
      return Math.max(0, below(x, y, z)) * 30;
    }
  }

  record Air(Terrain terrain) implements Goal {
    @Override
    public boolean reached(int x, int y, int z) {
      return terrain.ground(x, y + 1, z).is(Kind.OPEN);
    }

    @Override
    public float left(int x, int y, int z) {
      return 0;
    }
  }

  record Shore(Terrain terrain) implements Goal {
    @Override
    public boolean reached(int x, int y, int z) {
      return dry(x, y, z) && dry(x, y + 1, z);
    }

    /** A hole dug right next to the water fills up at once */
    private boolean dry(int x, int y, int z) {
      Ground here = terrain.ground(x, y, z);
      if (here.is(Kind.WATER)) return false;
      if (here.open() || here.is(Kind.LOW)) return true;
      return !(
        wet(x, y + 1, z) ||
        wet(x + 1, y, z) ||
        wet(x - 1, y, z) ||
        wet(x, y, z + 1) ||
        wet(x, y, z - 1)
      );
    }

    private boolean wet(int x, int y, int z) {
      return terrain.ground(x, y, z).is(Kind.WATER);
    }

    @Override
    public float left(int x, int y, int z) {
      return 0;
    }
  }

  /** Nobody gets closer to this than so many blocks, squared */
  record Keep(BlockPos from, double close) {}

  /** Diving or climbing doesn't count */
  record Away(
    BlockPos from,
    float distance,
    List<Keep> others,
    boolean dry,
    Terrain terrain
  ) implements Goal {
    private double far(int x, int z) {
      return Math.hypot(x - from.getX(), z - from.getZ());
    }

    @Override
    public boolean reached(int x, int y, int z) {
      return far(x, z) >= distance;
    }

    @Override
    public float left(int x, int y, int z) {
      double left = Math.max(0, distance - far(x, z)) * Finder.WALK * 1.5;
      // Nobody gets away fast by swimming, so land is worth a longer way
      boolean wet = terrain.ground(x, y, z).is(Kind.WATER);
      if (wet && dry) return Finder.NO;
      for (Keep it : others) {
        if (it.from.distToLowCornerSqr(x, y, z) < it.close) return Finder.NO;
      }
      return (float) (wet ? left + 100 : left);
    }
  }

  record Ashore(BlockPos from, Shore land) implements Goal {
    private double far(int x, int z) {
      return Math.hypot(x - from.getX(), z - from.getZ());
    }

    @Override
    public boolean reached(int x, int y, int z) {
      return far(x, z) > 6 && land.reached(x, y, z);
    }

    /** Best on the other side, and nobody looks for land down there */
    @Override
    public float left(int x, int y, int z) {
      double far = far(x, z);
      double left = Math.max(0, 40 - far) * 3;
      // Better all around it than right over its head
      left += Math.max(0, 5 - far) * 60;
      return (float) (land.wet(x, y + 1, z) ? left + 100 : left);
    }

    /** No time to think about it */
    @Override
    public int most() {
      return 3000;
    }
  }

  record Hidden(Vec3 eye, Terrain terrain) implements Goal {
    @Override
    public boolean reached(int x, int y, int z) {
      return !terrain.seen(eye, x, y, z);
    }

    @Override
    public float left(int x, int y, int z) {
      return terrain.ground(x, y, z).is(Kind.WATER) ? Finder.NO : 0;
    }

    @Override
    public boolean strict() {
      return true;
    }

    @Override
    public int most() {
      return 3000;
    }
  }

  record Level(int y) implements Goal {
    @Override
    public boolean reached(int x, int y, int z) {
      return y == this.y;
    }

    @Override
    public float left(int x, int y, int z) {
      return Math.abs(y - this.y) * (Finder.WALK + 2);
    }
  }

  /** Straight and diagonal steps, climbing takes longer than dropping */
  private static float ticks(int x, int y, int z) {
    int a = Math.abs(x);
    int b = Math.abs(z);
    float flat = Math.max(a, b) + 0.414F * Math.min(a, b);
    float high = y < 0 ? -y * 3 : y * 1.5F;
    return flat * Finder.WALK + high;
  }
}
