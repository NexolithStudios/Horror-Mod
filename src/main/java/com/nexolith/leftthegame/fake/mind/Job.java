package com.nexolith.leftthegame.fake.mind;

import com.nexolith.leftthegame.fake.body.Body;
import javax.annotation.Nullable;

/** Something people set out to do, made of many small acts */
public interface Job {
  /**
   * The next small thing, or null once there's nothing left to do. Worked
   * tells how the last one went.
   */
  @Nullable
  Act next(Body me, boolean worked);

  /** Doing nothing for a long time is the whole point of it */
  default boolean waits() {
    return false;
  }

  /** What they just did was worth it, even if it's not in the bag yet */
  default boolean pays() {
    return false;
  }
}
