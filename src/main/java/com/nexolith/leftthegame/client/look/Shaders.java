package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.nexolith.leftthegame.LeftTheGame;
import java.io.IOException;
import java.util.function.Consumer;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/** Loads our shaders and draws them over the whole screen */
public final class Shaders {

  private static final VertexFormat FORMAT = DefaultVertexFormat.BLIT_SCREEN;

  static ShaderInstance mist, glow, film;

  public static void register(RegisterShadersEvent event) {
    load(event, "mist", shader -> mist = shader);
    load(event, "glow", shader -> glow = shader);
    load(event, "film", shader -> film = shader);
  }

  /** If one is broken the world just looks normal, better than a crash */
  private static void load(
    RegisterShadersEvent event,
    String name,
    Consumer<ShaderInstance> keep
  ) {
    keep.accept(null);
    try {
      var files = event.getResourceProvider();
      var shader = new ShaderInstance(files, LeftTheGame.id(name), FORMAT);
      event.registerShader(shader, keep);
    } catch (IOException e) {
      LeftTheGame.LOGGER.error("The {} shader is broken", name, e);
    }
  }

  static boolean ready() {
    return mist != null && glow != null && film != null;
  }

  static void draw(ShaderInstance shader, RenderTarget to) {
    to.bindWrite(true);
    RenderSystem.setShader(() -> shader);
    RenderSystem.disableBlend();
    RenderSystem.disableDepthTest();
    RenderSystem.depthMask(false);
    BufferBuilder quad = Tesselator.getInstance().begin(
      VertexFormat.Mode.QUADS,
      FORMAT
    );
    quad.addVertex(0, 0, 0);
    quad.addVertex(1, 0, 0);
    quad.addVertex(1, 1, 0);
    quad.addVertex(0, 1, 0);
    BufferUploader.drawWithShader(quad.buildOrThrow());
    RenderSystem.depthMask(true);
    RenderSystem.enableDepthTest();
  }
}
