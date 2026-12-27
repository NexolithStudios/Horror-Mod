package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;

/** Nothing at all for a moment */
final class Rest implements Job {

  private final int ticks;
  private boolean left;
  private boolean over;

  Rest(int ticks) {
    this.ticks = ticks;
  }

  @Override
  public Act next(Body me, boolean worked) {
    if (over) return null;
    // Nobody sits down right where something came after them
    Act leave = left ? null : Do.leave(me);
    left = true;
    if (leave != null) return leave;
    over = true;
    return Do.pause(ticks);
  }

  @Override
  public boolean waits() {
    return true;
  }
}
