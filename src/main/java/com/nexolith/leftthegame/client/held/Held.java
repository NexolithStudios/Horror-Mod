package com.nexolith.leftthegame.client.held;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.nexolith.leftthegame.client.look.Film;
import com.nexolith.leftthegame.client.look.Frame;
import com.nexolith.leftthegame.client.look.Light;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws torches and lanterns in 3D, in a hand that really holds them */
public final class Held {

  private static final Minecraft MC = Minecraft.getInstance();
  private static final Vector3f DOWN = new Vector3f(0, -1, 0);
  private static final Vector3f UP = new Vector3f(0, 1, 0);
  /** What your left and right hand showed last, and how far down it was */
  private static final Item[] SHOWN = new Item[2];
  private static final float[] LOW = new float[2];

  /** In your own hand */
  public static void onHand(RenderHandEvent event) {
    var player = MC.player;
    ItemStack stack = event.getItemStack();
    boolean main = event.getHand() == InteractionHand.MAIN_HAND;
    boolean right = main == (player.getMainArm() == HumanoidArm.RIGHT);
    float low = event.getEquipProgress() * 1.2F;
    SHOWN[right ? 1 : 0] = stack.getItem();
    LOW[right ? 1 : 0] = low;
    BlockState state = stateOf(stack);
    if (state == null || player.isScoping()) return;
    event.setCanceled(true);
    int side = right ? 1 : -1;
    int light = event.getPackedLight();
    PoseStack pose = event.getPoseStack();
    MultiBufferSource buffers = event.getMultiBufferSource();
    float hit = Mth.sin(Mth.sqrt(event.getSwingProgress()) * Mth.PI) * 0.25F;
    float time = player.tickCount + Frame.partial(player);
    low += Mth.sin(time * 0.07F) * 0.012F;

    pose.pushPose();
    Vector3f elbow;
    if (hangs(state)) {
      pose.translate(side * (0.76F - hit), 0.16F - low, -1.22F - hit);
      elbow = new Vector3f(side * 0.32F, -0.45F, 0.85F);
    } else {
      pose.translate(side * (0.58F - hit), -0.38F - low, -0.92F - hit);
      elbow = new Vector3f(side * 0.32F, -0.75F, 0.58F);
    }
    if (!player.isInvisible()) {
      pose.pushPose();
      pose.mulPose(new Quaternionf().rotationTo(DOWN, elbow));
      pose.translate(side * 0.375F, -0.66F, 0);
      var arms = (PlayerRenderer) MC.getEntityRenderDispatcher().getRenderer(
        player
      );
      if (right) arms.renderRightHand(pose, buffers, light, player);
      else arms.renderLeftHand(pose, buffers, light, player);
      pose.popPose();
    }
    // Only half your pitch, or a lantern hits you in the face when you look up
    var camera = MC.gameRenderer.getMainCamera();
    var turn = new Quaternionf()
      .rotationX(camera.getXRot() * 0.5F * Mth.DEG_TO_RAD)
      .rotateY((camera.getYRot() + 180) * Mth.DEG_TO_RAD);
    draw(player, state, side, turn, pose, buffers, light);
    pose.popPose();
  }

  /** In anyone else's hand, or yours from the outside */
  public static boolean inHand(
    LivingEntity holder,
    ItemStack stack,
    HumanoidArm arm,
    EntityModel<?> model,
    PoseStack pose,
    MultiBufferSource buffers,
    int light
  ) {
    BlockState state = stateOf(stack);
    if (
      state == null || !(model instanceof HumanoidModel<?> body)
    ) return false;
    boolean right = arm == HumanoidArm.RIGHT;
    ModelPart part = right ? body.rightArm : body.leftArm;
    var turn = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
    pose.pushPose();
    body.translateToHand(arm, pose);
    pose.translate(right ? -0.0625F : 0.0625F, 0.55F, 0);
    // Undo the arm's own turn, so down is really down
    pose.mulPose(turn.conjugate());
    pose.mulPose(Axis.ZP.rotationDegrees(180));
    var world = new Quaternionf().rotationY(yaw(holder) + Mth.PI);
    draw(holder, state, right ? 1 : -1, world, pose, buffers, light);
    pose.popPose();
    return true;
  }

  /** Draws it with the fist at the origin. "turn" goes from world directions to the ones here */
  private static void draw(
    LivingEntity holder,
    BlockState state,
    int side,
    Quaternionf turn,
    PoseStack pose,
    MultiBufferSource buffers,
    int light
  ) {
    boolean hangs = hangs(state);
    Vector3f down = Swing.down(holder).toVector3f().rotate(turn);
    var lean = hangs
      ? new Quaternionf().rotationTo(DOWN, down).rotateY(0.6F)
      : new Quaternionf()
          .rotationZ(side * -0.12F)
          .rotateX(-0.25F)
          .rotateY(0.7F);
    pose.pushPose();
    pose.mulPose(lean);
    pose.scale(0.93F, 0.93F, 0.93F);
    pose.translate(-0.5F, hangs ? -0.9F : -0.2F, -0.5F);
    boolean out = Glow.of(holder, state) == 0;
    int sky = LightTexture.sky(light);
    // Below open sky it would be white instead of warm
    if (Film.drawing()) sky = Math.min(sky, 14);
    int bright = out ? light : LightTexture.pack(15, sky);
    int overlay = OverlayTexture.NO_OVERLAY;
    MC.getBlockRenderer().renderSingleBlock(
      state,
      pose,
      buffers,
      bright,
      overlay,
      ModelData.EMPTY,
      null
    );
    pose.popPose();
    // Lanterns have no open flame, and redstone torches have none at all
    if (out || !(state.getBlock() instanceof TorchBlock torch)) return;
    boolean soul = torch.getDescriptionId().contains("soul");
    var id = ResourceLocation.withDefaultNamespace(
      soul ? "block/soul_fire_0" : "block/fire_0"
    );
    var fire = MC.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
    var quads = buffers.getBuffer(
      RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS)
    );
    Vector3f tip = new Vector3f(0, 0.34F, 0).rotate(lean);
    Vector3f up = Swing.up(holder).toVector3f().rotate(turn);
    pose.pushPose();
    pose.translate(tip.x, tip.y, tip.z);
    pose.mulPose(new Quaternionf().rotationTo(UP, up));
    // Two crossed squares
    for (int i = 0; i < 8; i++) {
      boolean end = i % 4 == 1 || i % 4 == 2;
      boolean top = i % 4 > 1;
      float x = end ? 0.08F : -0.08F;
      quads
        .addVertex(pose.last(), x, top ? 0.27F : 0, i < 4 ? x : -x)
        .setColor(Light.flame())
        .setUv(
          end ? fire.getU1() : fire.getU0(),
          top ? fire.getV0() : fire.getV1()
        )
        .setOverlay(overlay)
        .setLight(LightTexture.FULL_BRIGHT)
        .setNormal(pose.last(), 0, 1, 0);
    }
    pose.popPose();
  }

  /** Sneaking lowers your arms again, and then a lantern would sink into the floor */
  public static void raise(
    LivingEntity holder,
    ModelPart right,
    ModelPart left
  ) {
    float up = holder.isCrouching() ? 1.7F : 1.3F;
    raise(right, inArm(holder, HumanoidArm.RIGHT), 1, up);
    raise(left, inArm(holder, HumanoidArm.LEFT), -1, up);
  }

  private static void raise(
    ModelPart arm,
    ItemStack stack,
    int side,
    float up
  ) {
    BlockState state = stateOf(stack);
    if (state == null) return;
    arm.xRot = arm.xRot * 0.15F - up;
    arm.yRot = side * (hangs(state) ? 0.1F : 0.5F);
  }

  /** Where the light in that arm is in the world */
  static Vec3 at(LivingEntity holder, ItemStack stack, int side) {
    float partial = Frame.partial(holder);
    BlockState state = stateOf(stack);
    boolean torch = state != null && !hangs(state);
    Vec3 eye = holder.getEyePosition(partial);
    if (holder != MC.player || !MC.options.getCameraType().isFirstPerson()) {
      Vec3 hand = new Vec3(side * -0.5, torch ? 0 : -0.9, 0.5);
      return eye.add(hand.yRot(-yaw(holder)));
    }
    // Your own hand is always drawn as if your field of view was 70
    double wide = Math.tan(Math.toRadians(MC.options.fov().get()) / 2) / 0.7;
    double up = torch ? 0 : hangs(state) ? -0.3 : -0.65;
    // It rises with your hand, once the last item is out of the way. With F1 there's no hand to wait for
    int hand = side > 0 ? 1 : 0;
    if (!MC.options.hideGui) up -= stack.is(SHOWN[hand]) ? LOW[hand] : 1.2;
    return eye.add(
      new Vec3(side * -0.58 * wide, up * wide, 0.92)
        .xRot(-holder.getViewXRot(partial) * Mth.DEG_TO_RAD)
        .yRot(-holder.getViewYRot(partial) * Mth.DEG_TO_RAD)
    );
  }

  static ItemStack inArm(LivingEntity holder, HumanoidArm arm) {
    return holder.getMainArm() == arm
      ? holder.getMainHandItem()
      : holder.getOffhandItem();
  }

  static boolean hangs(BlockState state) {
    return state != null && state.getBlock() instanceof LanternBlock;
  }

  /** The block to draw for it, or null if we don't hold it in a special way */
  static BlockState stateOf(ItemStack stack) {
    if (!(stack.getItem() instanceof BlockItem item)) return null;
    BlockState state = item.getBlock().defaultBlockState();
    if (state.getBlock() instanceof BaseTorchBlock) return state;
    return hangs(state) ? state.setValue(LanternBlock.HANGING, true) : null;
  }

  private static float yaw(LivingEntity holder) {
    float partial = Frame.partial(holder);
    return (
      Mth.rotLerp(partial, holder.yBodyRotO, holder.yBodyRot) * Mth.DEG_TO_RAD
    );
  }
}
