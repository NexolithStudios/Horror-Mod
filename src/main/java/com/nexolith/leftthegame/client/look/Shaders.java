package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.nexolith.leftthegame.LeftTheGame;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL20;

/** Loads our shaders and draws them over a whole picture */
public final class Shaders {

  private static final List<String> NAMES = List.of(
    "clouds",
    "sky",
    "shadow",
    "keep",
    "occlusion",
    "light",
    "haze",
    "merge",
    "mist",
    "glow",
    "shrink",
    "grow",
    "finish"
  );
  private static final VertexFormat FORMAT = DefaultVertexFormat.BLIT_SCREEN;
  private static final Matrix4f NONE = new Matrix4f();

  private static final Map<String, ShaderInstance> LOADED = new HashMap<>();
  private static VertexBuffer quad;

  public static void register(RegisterShadersEvent event) {
    LOADED.clear();
    NAMES.forEach(name -> load(event, name));
  }

  /** If one is broken the world just looks normal, better than a crash */
  private static void load(RegisterShadersEvent event, String name) {
    try {
      var files = event.getResourceProvider();
      // This one draws the land and everyone on it, all others just fill a picture
      var format = name.equals("shadow")
        ? DefaultVertexFormat.POSITION_TEX
        : FORMAT;
      var shader = new ShaderInstance(files, LeftTheGame.id(name), format);
      // If its two halves don't fit together, the game only mentions it in the log
      int linked = GlStateManager.glGetProgrami(
        shader.getId(),
        GL20.GL_LINK_STATUS
      );
      if (linked == 0) {
        shader.close();
        throw new IOException("This graphics card can't use it");
      }
      event.registerShader(shader, done -> LOADED.put(name, done));
    } catch (IOException e) {
      LeftTheGame.LOGGER.error("The {} shader is broken", name, e);
    }
  }

  static boolean ready() {
    return LOADED.size() == NAMES.size();
  }

  static ShaderInstance get(String name) {
    return LOADED.get(name);
  }

  /** Gives it everything we know about this frame, plus whatever only it needs */
  static void draw(
    String name,
    RenderTarget to,
    Consumer<ShaderInstance> more
  ) {
    ShaderInstance shader = get(name);
    Frame.fill(shader);
    Mood.fill(shader);
    more.accept(shader);
    again(name, to);
  }

  /** Once more with the same values as last time */
  static void again(String name, RenderTarget to) {
    to.bindWrite(true);
    RenderSystem.disableBlend();
    RenderSystem.disableDepthTest();
    RenderSystem.depthMask(false);
    if (quad == null) quad = quad();
    quad.bind();
    quad.drawWithShader(NONE, NONE, get(name));
    VertexBuffer.unbind();
    RenderSystem.depthMask(true);
    RenderSystem.enableDepthTest();
  }

  private static VertexBuffer quad() {
    BufferBuilder corners = Tesselator.getInstance().begin(
      VertexFormat.Mode.QUADS,
      FORMAT
    );
    corners.addVertex(0, 0, 0);
    corners.addVertex(1, 0, 0);
    corners.addVertex(1, 1, 0);
    corners.addVertex(0, 1, 0);
    VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
    buffer.bind();
    buffer.upload(corners.buildOrThrow());
    return buffer;
  }
}
