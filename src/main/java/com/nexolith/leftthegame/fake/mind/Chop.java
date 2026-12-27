package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import com.nexolith.leftthegame.fake.way.Goal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;

/** One tree after the other until there's enough wood */
final class Chop implements Job {

  private final int wanted;
  private List<BlockPos> tree = List.of();
  @Nullable
  private BlockPos foot;
  @Nullable
  private BlockPos log;
  private boolean under;
  private int empty;

  Chop(int wanted) {
    this.wanted = wanted;
  }

  @Override
  public Act next(Body me, boolean worked) {
    if (!worked && log != null) tree.remove(log);
    if (!worked && log == null && foot != null) {
      me.eyes().giveUp(foot);
      tree = List.of();
    }
    log = null;
    BlockPos next = reachable(me);
    if (next != null) {
      log = next;
      return Do.dig(next);
    }
    // The rest hangs above, so into the gap where the trunk was
    if (!tree.isEmpty() && !under && foot != null) {
      under = true;
      if (me.terrain.stands(foot)) return Do.walk(Goal.at(foot));
    }
    var drop = me.eyes().drop(7, item ->
      item.getItem().is(ItemTags.LOGS) ||
      item.getItem().is(ItemTags.SAPLINGS) ||
      item.getItem().getFoodProperties(me) != null
    );
    if (drop != null) return new Fetch(drop);
    if (me.bag.count(ItemTags.LOGS) >= wanted) return null;
    foot = me.eyes().tree();
    if (foot == null || ++empty > 8) return null;
    tree = whole(me, foot);
    under = false;
    return Do.reach(foot, false);
  }

  /** Eye height first, then down, then up. That's how it's done */
  @Nullable
  private BlockPos reachable(Body me) {
    if (tree.isEmpty()) return null;
    tree.removeIf(pos -> {
      var state = me.terrain.state(pos);
      return state == null || !state.is(BlockTags.LOGS);
    });
    int eye = foot == null ? 0 : foot.getY() + 1;
    return tree
      .stream()
      .filter(pos -> pos.closerToCenterThan(me.getEyePosition(), 4.6))
      .filter(me.hands::reaches)
      .min(Comparator.comparingInt(pos ->
        pos.getY() > eye ? pos.getY() - eye + 2 : eye - pos.getY()
      ))
      .orElse(null);
  }

  /** Everything made of wood that hangs together */
  private static List<BlockPos> whole(Body me, BlockPos foot) {
    List<BlockPos> logs = new ArrayList<>();
    Deque<BlockPos> open = new ArrayDeque<>(List.of(foot));
    while (!open.isEmpty() && logs.size() < 40) {
      BlockPos pos = open.poll();
      if (logs.contains(pos)) continue;
      var state = me.terrain.state(pos);
      if (state == null || !state.is(BlockTags.LOGS)) continue;
      logs.add(pos);
      for (BlockPos near : BlockPos.betweenClosed(
        pos.offset(-1, 0, -1),
        pos.offset(1, 1, 1)
      )) {
        open.add(near.immutable());
      }
    }
    return logs;
  }
}
