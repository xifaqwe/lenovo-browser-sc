package com.sohu.inputmethod.sogou;

final class TapCount {
  static final int GAP = 2500;
  private int count, session;
  private long last, pressAt;
  private boolean pending, marked, neutral;

  static boolean bang(int key) {
    return key == 33 || key == 0xff01;
  }

  static boolean bang(CharSequence s) {
    if (s == null) return false;
    int i = s.length() - 1;
    while (i >= 0 && Character.isWhitespace(s.charAt(i))) i--;
    return i >= 0 && bang(s.charAt(i));
  }

  void press(boolean hit, long now) {
    pending = true;
    marked = hit;
    neutral = false;
    pressAt = now;
  }

  void neutral(long now) {
    pending = true;
    marked = false;
    neutral = true;
    pressAt = now;
  }

  void clear() {
    count = 0;
    last = 0;
    pending = false;
    marked = false;
    neutral = false;
    session = 0;
  }

  boolean active() {
    return count > 0;
  }

  boolean marked(long now) {
    return pending && marked && now - pressAt <= GAP;
  }

  int step(boolean hit, long now, int editor) {
    if (!pending && last != 0 && now - last < 65) return -1;
    if (pending && neutral) {
      pending = false;
      marked = false;
      boolean fresh = now - pressAt <= 500;
      neutral = false;
      if (fresh) return -1;
    }
    hit = hit || marked(now);
    pending = false;
    marked = false;
    if (!hit) {
      clear();
      return 0;
    }
    if (editor != session || now - last > GAP) count = 0;
    session = editor;
    last = now;
    if (++count >= 10) {
      count = 0;
      return 10;
    }
    return count;
  }
}
