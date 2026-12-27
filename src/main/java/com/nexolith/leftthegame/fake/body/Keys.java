package com.nexolith.leftthegame.fake.body;

/** What this person is holding down right now */
public final class Keys {

  public boolean forward;
  public boolean back;
  public boolean left;
  public boolean right;
  public boolean jump;
  public boolean sneak;
  public boolean sprint;

  public void letGo() {
    forward = back = left = right = jump = sneak = sprint = false;
  }

  public boolean walking() {
    return forward != back || left != right;
  }

  /** The keys that lead most directly there, there are only eight ways */
  public void walk(float degreesOff) {
    int way = Math.floorMod(Math.round(degreesOff / 45), 8);
    forward = way == 0 || way == 1 || way == 7;
    right = way >= 1 && way <= 3;
    back = way >= 3 && way <= 5;
    left = way >= 5;
  }

  float ahead() {
    return forward == back ? 0 : forward ? 1 : -1;
  }

  float sideways() {
    return left == right ? 0 : left ? 1 : -1;
  }
}
