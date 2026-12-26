package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/**
 * Draws somebody into other buffers than usual, or in another way. Armor made with GeckoLib doesn't
 * take the buffers it gets and asks the game for some, so for that long the game hands out these.
 * Some mods keep whatever they get. That's why there's only one of these, and as soon as nobody
 * gets drawn anymore it does the same as the game's own
 */
public final class Buffers extends MultiBufferSource.BufferSource {

  private static final Buffers OURS = new Buffers();
  private static Step now;

  /** Where everything goes, in which way, and what it was like before that */
  private record Step(
    MultiBufferSource into,
    UnaryOperator<RenderType> way,
    Step before
  ) {}

  private Buffers() {
    // This one never gets used, but there has to be one
    super(new ByteBufferBuilder(16), new LinkedHashMap<>());
  }

  /** null when the game should use its own */
  public static Buffers now() {
    return now == null ? null : OURS;
  }

  static void during(
    MultiBufferSource into,
    UnaryOperator<RenderType> way,
    Consumer<MultiBufferSource> draw
  ) {
    Step before = now;
    now = new Step(into, way, before);
    try {
      draw.accept(OURS);
    } finally {
      now = before;
    }
  }

  /** When somebody rides on somebody else it can go into these same buffers, just one step back */
  private static <T> T use(
    BiFunction<MultiBufferSource, UnaryOperator<RenderType>, T> how
  ) {
    Step step = now;
    if (step == null) {
      var game = Minecraft.getInstance().renderBuffers().bufferSource();
      return how.apply(game, type -> type);
    }
    now = step.before;
    try {
      return how.apply(step.into, step.way);
    } finally {
      now = step;
    }
  }

  private static void end(
    BiConsumer<BufferSource, UnaryOperator<RenderType>> how
  ) {
    use((into, way) -> {
      if (into instanceof BufferSource game) how.accept(game, way);
      return null;
    });
  }

  @Override
  public VertexConsumer getBuffer(RenderType type) {
    return use((into, way) -> into.getBuffer(way.apply(type)));
  }

  @Override
  public void endLastBatch() {
    end((game, way) -> game.endLastBatch());
  }

  @Override
  public void endBatch() {
    end((game, way) -> game.endBatch());
  }

  @Override
  public void endBatch(RenderType type) {
    end((game, way) -> game.endBatch(way.apply(type)));
  }
}
