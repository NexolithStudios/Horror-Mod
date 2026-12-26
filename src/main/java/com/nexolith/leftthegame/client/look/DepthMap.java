package com.nexolith.leftthegame.client.look;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** A picture without colors that only knows how far away things are */
final class DepthMap extends RenderTarget {

  DepthMap(int width, int height) {
    super(true);
    createBuffers(width, height, false);
  }

  @Override
  public void createBuffers(int width, int height, boolean clearError) {
    this.width = viewWidth = width;
    this.height = viewHeight = height;
    int flat = GL11.GL_TEXTURE_2D;
    int nearest = GL11.GL_NEAREST;
    int edge = GL12.GL_CLAMP_TO_EDGE;
    depthBufferId = TextureUtil.generateTextureId();
    GlStateManager._bindTexture(depthBufferId);
    GlStateManager._texParameter(flat, GL11.GL_TEXTURE_MIN_FILTER, nearest);
    GlStateManager._texParameter(flat, GL11.GL_TEXTURE_MAG_FILTER, nearest);
    GlStateManager._texParameter(flat, GL11.GL_TEXTURE_WRAP_S, edge);
    GlStateManager._texParameter(flat, GL11.GL_TEXTURE_WRAP_T, edge);
    GlStateManager._texImage2D(
      flat,
      0,
      GL14.GL_DEPTH_COMPONENT24,
      width,
      height,
      0,
      GL11.GL_DEPTH_COMPONENT,
      GL11.GL_FLOAT,
      null
    );
    frameBufferId = GlStateManager.glGenFramebuffers();
    GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, frameBufferId);
    GlStateManager._glFramebufferTexture2D(
      GL30.GL_FRAMEBUFFER,
      GL30.GL_DEPTH_ATTACHMENT,
      flat,
      depthBufferId,
      0
    );
    GL11.glDrawBuffer(GL11.GL_NONE);
    GL11.glReadBuffer(GL11.GL_NONE);
    checkStatus();
    wipe();
  }

  void wipe() {
    bindWrite(true);
    RenderSystem.depthMask(true);
    RenderSystem.clearDepth(1);
    RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, false);
  }
}
