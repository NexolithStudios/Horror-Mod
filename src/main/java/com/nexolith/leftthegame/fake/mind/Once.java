package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;

/** Just this one thing */
final class Once implements Job {

  private final Act act;
  private boolean over;

  Once(Act act) {
    this.act = act;
  }

  @Override
  public Act next(Body me, boolean worked) {
    if (over) return null;
    over = true;
    return act;
  }
}
