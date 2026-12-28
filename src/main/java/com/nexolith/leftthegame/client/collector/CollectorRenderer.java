package com.nexolith.leftthegame.client.collector;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.entity.CollectorEntity;
import com.nexolith.leftthegame.entity.ModEntities;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Pitch black apart from what glows. You don't get a good look at him until the end */
public final class CollectorRenderer
  extends GeoEntityRenderer<CollectorEntity>
{

  public static void register(EntityRenderersEvent.RegisterRenderers event) {
    event.registerEntityRenderer(
      ModEntities.COLLECTOR.get(),
      CollectorRenderer::new
    );
  }

  public CollectorRenderer(EntityRendererProvider.Context context) {
    super(
      context,
      new DefaultedEntityGeoModel<>(LeftTheGame.id("collector"), "head")
    );
    addRenderLayer(new AutoGlowingGeoLayer<>(this));
  }

  @Override
  public void actuallyRender(
    PoseStack pose,
    CollectorEntity him,
    BakedGeoModel model,
    RenderType type,
    MultiBufferSource buffers,
    VertexConsumer buffer,
    boolean glowing,
    float partial,
    int light,
    int overlay,
    int color
  ) {
    if (!glowing) color = 0xFF000000;
    super.actuallyRender(
      pose,
      him,
      model,
      type,
      buffers,
      buffer,
      glowing,
      partial,
      light,
      overlay,
      color
    );
    model
      .getBone("head")
      .map(GeoBone::getWorldPosition)
      .ifPresent(at -> him.head = new Vec3(at.x, at.y, at.z));
  }
}
