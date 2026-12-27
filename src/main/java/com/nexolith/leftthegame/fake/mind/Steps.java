package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Ground.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** For walking without a plan, in a fight for example */
final class Steps {

  /** Nothing deep or burning in this direction */
  static boolean safe(Body me, float yaw) {
    Vec3 to = ahead(me, yaw);
    int x = Mth.floor(to.x);
    int z = Mth.floor(to.z);
    int y = me.getBlockY();
    for (int i = y + 1; i >= y - 3; i--) {
      var ground = me.terrain.ground(x, i, z);
      if (ground.is(Kind.BAD)) return false;
      if (!ground.is(Kind.OPEN)) return true;
    }
    return false;
  }

  /** And no high grass over there, nobody can fight in that */
  static boolean clear(Body me, float yaw) {
    BlockPos eyes = BlockPos.containing(ahead(me, yaw));
    var state = me.level().getBlockState(eyes);
    return state.getShape(me.level(), eyes).isEmpty() && safe(me, yaw);
  }

  /** Where their eyes would be after one more step */
  private static Vec3 ahead(Body me, float yaw) {
    Vec3 way = Vec3.directionFromRotation(0, yaw);
    return me.getEyePosition().add(way.scale(1.1));
  }
}
