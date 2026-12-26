package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.nexolith.leftthegame.LeftTheGame;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;

/** 16 by 16 by 16 blocks of the land, boiled down to what shadows need */
final class Piece implements BlockGetter {

  private static final Minecraft MC = Minecraft.getInstance();
  private static final Direction[] SIDES = Direction.values();
  /** Marks faces without holes in them */
  private static final float SOLID = -1;
  /** Blocks that made trouble before. Once in the log is enough */
  private static final Set<Block> BROKEN = ConcurrentHashMap.newKeySet();

  final SectionPos at;
  /** Close ones also get the faces in the dark and all the small stuff */
  final boolean near;
  /** Faces the sky can see, and faces only a lamp can */
  VertexBuffer open, dark;
  final BitSet solid = new BitSet(4096);
  final BitSet water = new BitSet(4096);
  final BitSet running = new BitSet(4096);
  /** Torches, lava, glowstone and so on */
  final BitSet shining = new BitSet(4096);
  /** Flames. Their sides are just as bright as their top */
  final BitSet flame = new BitSet(4096);
  final List<Lamps.Lamp> lamps = new ArrayList<>();

  private final ClientLevel level;
  private final LayerLightEventListener sky;
  /** These blocks and the ones on all six sides, copied so nothing changes while we work */
  private final List<PalettedContainer<BlockState>> blocks = new ArrayList<>();
  private final RandomSource random = RandomSource.create();
  /** How many more faces of this block have no shade than have one */
  private int bright;
  private ByteBufferBuilder[] memory;
  private BufferBuilder openFaces, darkFaces;
  private MeshData openMesh, darkMesh;

  Piece(ClientLevel level, SectionPos at, boolean near) {
    this.level = level;
    this.at = at;
    this.near = near;
    sky = level.getLightEngine().getLayerListener(LightLayer.SKY);
    blocks.add(copy(at.x(), at.y(), at.z()));
    if (blocks.getFirst() == null) return;
    for (Direction side : SIDES) {
      blocks.add(
        copy(
          at.x() + side.getStepX(),
          at.y() + side.getStepY(),
          at.z() + side.getStepZ()
        )
      );
    }
  }

  @Nullable
  private PalettedContainer<BlockState> copy(int x, int y, int z) {
    if (y < level.getMinSection() || y >= level.getMaxSection()) return null;
    LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
    if (chunk == null) return null;
    LevelChunkSection section = chunk.getSection(
      level.getSectionIndexFromSectionY(y)
    );
    return section.hasOnlyAir() ? null : section.getStates().copy();
  }

  /** Runs on another thread, so it can take its time */
  void build() {
    if (blocks.getFirst() == null) return;
    memory = new ByteBufferBuilder[] {
      new ByteBufferBuilder(1 << 16),
      new ByteBufferBuilder(1 << 14),
    };
    openFaces = faces(memory[0]);
    darkFaces = faces(memory[1]);
    BlockPos from = at.origin();
    for (BlockPos pos : BlockPos.betweenClosed(from, from.offset(15, 15, 15))) {
      BlockState state = getBlockState(pos);
      if (state.isAir()) continue;
      try {
        add(state, pos);
      } catch (RuntimeException e) {
        // Some blocks of other mods ask for things we don't have. Then only that block has no shadow
        Block block = state.getBlock();
        if (!BROKEN.add(block)) continue;
        LeftTheGame.LOGGER.warn("No shadow from {}", block, e);
      }
    }
    openMesh = openFaces.build();
    darkMesh = darkFaces.build();
    blocks.clear();
  }

  private void add(BlockState state, BlockPos pos) {
    if (near) {
      int i = Levels.index(pos);
      FluidState fluid = state.getFluidState();
      boolean wet = fluid.is(FluidTags.WATER);
      solid.set(i, state.isSolidRender(this, pos));
      water.set(i, wet);
      running.set(i, wet && !fluid.isSource());
      Lamps.Lamp lamp = Lamps.of(this, pos, state);
      if (lamp != null) lamps.add(lamp);
      shining.set(i, state.getLightEmission(this, pos) > 9);
    } else if (!state.blocksMotion()) return;
    bright = 0;
    if (state.getRenderShape() == RenderShape.MODEL) model(state, pos);
    if (near) flame.set(Levels.index(pos), bright > 0);
    if (state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED) {
      for (AABB box : state.getShape(this, pos).toAabbs()) box(box, pos);
    }
  }

  boolean isIn(ClientLevel world) {
    return level == world;
  }

  /** Back on the main thread */
  void upload() {
    open = upload(openMesh);
    dark = upload(darkMesh);
    openMesh = darkMesh = null;
    openFaces = darkFaces = null;
    if (memory != null) for (ByteBufferBuilder each : memory) each.close();
    memory = null;
  }

  void close() {
    if (open != null) open.close();
    if (dark != null) dark.close();
  }

  private static BufferBuilder faces(ByteBufferBuilder memory) {
    return new BufferBuilder(
      memory,
      VertexFormat.Mode.QUADS,
      DefaultVertexFormat.POSITION_TEX
    );
  }

  @Nullable
  private static VertexBuffer upload(@Nullable MeshData mesh) {
    if (mesh == null) return null;
    VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
    buffer.bind();
    buffer.upload(mesh);
    return buffer;
  }

  private void model(BlockState state, BlockPos pos) {
    var model = MC.getBlockRenderer().getBlockModel(state);
    long seed = state.getSeed(pos);
    random.setSeed(seed);
    var types = model.getRenderTypes(state, random, ModelData.EMPTY);
    // Light goes right through glass and ice
    if (types.contains(RenderType.translucent())) return;
    Vec3 nudge = state.getOffset(this, pos);
    var next = new BlockPos.MutableBlockPos();
    for (Direction side : SIDES) {
      next.setWithOffset(pos, side);
      if (!Block.shouldRenderFace(state, this, pos, side, next)) continue;
      // Two leaves next to each other share a face, and once is enough
      boolean twice =
        side.getAxisDirection() == Direction.AxisDirection.NEGATIVE &&
        state.getBlock() instanceof LeavesBlock &&
        getBlockState(next).is(state.getBlock());
      if (twice) continue;
      random.setSeed(seed);
      quads(
        model.getQuads(state, side, random, ModelData.EMPTY, null),
        pos,
        nudge,
        sky.getLightValue(next) > 0
      );
    }
    random.setSeed(seed);
    quads(
      model.getQuads(state, null, random, ModelData.EMPTY, null),
      pos,
      nudge,
      seen(pos)
    );
  }

  private boolean seen(BlockPos pos) {
    return sky.getLightValue(pos) > 0 || sky.getLightValue(pos.above()) > 0;
  }

  private void quads(
    List<BakedQuad> quads,
    BlockPos pos,
    Vec3 nudge,
    boolean seen
  ) {
    if (!seen && !near) return;
    BufferBuilder to = seen ? openFaces : darkFaces;
    float x = (float) ((pos.getX() & 15) + nudge.x);
    float y = (float) ((pos.getY() & 15) + nudge.y);
    float z = (float) ((pos.getZ() & 15) + nudge.z);
    for (BakedQuad quad : quads) {
      bright += quad.isShade() ? -1 : 1;
      int[] data = quad.getVertices();
      for (int corner = 0; corner < 4; corner++) {
        int i = corner * IQuadTransformer.STRIDE;
        int p = i + IQuadTransformer.POSITION;
        int uv = i + IQuadTransformer.UV0;
        to
          .addVertex(
            x + Float.intBitsToFloat(data[p]),
            y + Float.intBitsToFloat(data[p + 1]),
            z + Float.intBitsToFloat(data[p + 2])
          )
          .setUv(
            Float.intBitsToFloat(data[uv]),
            Float.intBitsToFloat(data[uv + 1])
          );
      }
    }
  }

  /** Chests, beds and the like have no normal model, but a box is close enough */
  private void box(AABB box, BlockPos pos) {
    boolean seen = seen(pos);
    if (!seen && !near) return;
    BufferBuilder to = seen ? openFaces : darkFaces;
    BlockPos in = pos.subtract(at.origin());
    AABB b = box.move(in);
    double[][] c = {
      { b.minX, b.maxX },
      { b.minY, b.maxY },
      { b.minZ, b.maxZ },
    };
    int[] around = { 0, 0, 1, 0, 1, 1, 0, 1 };
    for (int axis = 0; axis < 3; axis++) {
      for (int end = 0; end < 2; end++) {
        for (int corner = 0; corner < 8; corner += 2) {
          double[] p = new double[3];
          p[axis] = c[axis][end];
          int u = (axis + 1) % 3;
          int v = (axis + 2) % 3;
          p[u] = c[u][around[corner]];
          p[v] = c[v][around[corner + 1]];
          to
            .addVertex((float) p[0], (float) p[1], (float) p[2])
            .setUv(SOLID, SOLID);
        }
      }
    }
  }

  @Override
  public BlockState getBlockState(BlockPos pos) {
    int x = (pos.getX() >> 4) - at.x();
    int y = (pos.getY() >> 4) - at.y();
    int z = (pos.getZ() >> 4) - at.z();
    int part = 0;
    if (x != 0 || y != 0 || z != 0) {
      if (Math.abs(x) + Math.abs(y) + Math.abs(z) > 1) return air();
      part = 1 + Direction.fromDelta(x, y, z).ordinal();
    }
    var states = blocks.get(part);
    if (states == null) return air();
    return states.get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
  }

  private static BlockState air() {
    return Blocks.AIR.defaultBlockState();
  }

  @Override
  public FluidState getFluidState(BlockPos pos) {
    return getBlockState(pos).getFluidState();
  }

  @Nullable
  @Override
  public BlockEntity getBlockEntity(BlockPos pos) {
    return null;
  }

  @Override
  public int getHeight() {
    return level.getHeight();
  }

  @Override
  public int getMinBuildHeight() {
    return level.getMinBuildHeight();
  }
}
