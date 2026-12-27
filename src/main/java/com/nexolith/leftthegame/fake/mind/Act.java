package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;

/** One small thing that takes a moment, called every tick until it's over */
public interface Act {
  enum Result {
    GOING,
    DONE,
    FAILED,
  }

  Result tick(Body me);
}
