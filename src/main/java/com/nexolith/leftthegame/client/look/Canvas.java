package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.nexolith.leftthegame.mixin.RenderTargetAccessor;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** A picture nobody sees, for the steps in between. It can hold light brighter than white */
public final class Canvas extends TextureTarget {

  private static final Map<String, Canvas> ALL = new HashMap<>();

  private Canvas(int width, int height, boolean depth) {
    super(width, height, depth, false);
    setFilterMode(GL11.GL_LINEAR);
  }

  @Override
  public void createBuffers(int width, int height, boolean clearError) {
    super.createBuffers(width, height, clearError);
    GlStateManager._bindTexture(colorTextureId);
    GlStateManager._texImage2D(
      GL11.GL_TEXTURE_2D,
      0,
      GL30.GL_RGBA16F,
      width,
      height,
      0,
      GL11.GL_RGBA,
      GL11.GL_FLOAT,
      null
    );
    clear(clearError);
    unbindRead();
  }

  static Canvas get(String name, int width, int height) {
    return get(name, width, height, false);
  }

  /** The one with that name, made new if the size changed */
  static Canvas get(String name, int width, int height, boolean depth) {
    int w = Math.max(width, 1);
    int h = Math.max(height, 1);
    Canvas old = ALL.get(name);
    if (old != null && old.width == w && old.height == h) return old;
    if (old != null) old.destroyBuffers();
    Canvas canvas = new Canvas(w, h, depth);
    ALL.put(name, canvas);
    return canvas;
  }

  /** Gives the graphics card its memory back */
  static void free() {
    ALL.values().forEach(RenderTarget::destroyBuffers);
    ALL.clear();
  }

  /** From now on everything meant for this one ends up in that texture */
  static void swap(RenderTarget target, int texture) {
    int kind = GL30.GL_FRAMEBUFFER;
    GlStateManager._glBindFramebuffer(kind, target.frameBufferId);
    GlStateManager._glFramebufferTexture2D(
      kind,
      GL30.GL_COLOR_ATTACHMENT0,
      GL11.GL_TEXTURE_2D,
      texture,
      0
    );
    ((RenderTargetAccessor) target).setColorTextureId(texture);
  }

  static void copy(RenderTarget from, RenderTarget to, boolean depth) {
    int what = GL11.GL_COLOR_BUFFER_BIT;
    if (depth) what |= GL11.GL_DEPTH_BUFFER_BIT;
    int read = GL30.GL_READ_FRAMEBUFFER;
    int write = GL30.GL_DRAW_FRAMEBUFFER;
    GlStateManager._glBindFramebuffer(read, from.frameBufferId);
    GlStateManager._glBindFramebuffer(write, to.frameBufferId);
    GL30.glBlitFramebuffer(
      0,
      0,
      from.width,
      from.height,
      0,
      0,
      to.width,
      to.height,
      what,
      GL11.GL_NEAREST
    );
  }
}
