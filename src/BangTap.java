package com.sohu.inputmethod.sogou;

import android.app.KeyguardManager;
import android.content.*;
import android.inputmethodservice.InputMethodService;
import android.os.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;
import java.util.Locale;

public final class BangTap {
  private static final TapCount taps = new TapCount();
  private static final StringBuilder letterBuf = new StringBuilder();
  private static long lastLetterAt;
  private static char lastLetter;
  private static volatile boolean triggerLoaded = false, letterEnabled = false;
  private static volatile String letterCode = "ashdakai";
  private static long requestSerial, shownAt;
  private static boolean browserShown;

  private static boolean ui() {
    return Looper.myLooper() == Looper.getMainLooper();
  }

  private static boolean modeKey(int code, String label) {
    if (label != null) {
      String t = label.trim();
      if (t.length() > 0 && t.length() <= 4 && t.indexOf('符') >= 0) return true;
    }
    return false;
  }

  private static String cleanCode(String raw) {
    if (raw == null) return "";
    StringBuilder b = new StringBuilder();
    String s = raw.toLowerCase(Locale.US);
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c >= 'a' && c <= 'z' && b.length() < 12) b.append(c);
    }
    return b.toString();
  }

  static void refreshTrigger(Context c) {
    try {
      SharedPreferences sp = c.getApplicationContext().getSharedPreferences("ash_browser_ui", 0);
      letterEnabled = sp.getBoolean("letters_enabled", false);
      String raw = sp.getString("letters_code", "ashdakai");
      letterCode = cleanCode(raw);
    } catch (Exception e) {
      letterEnabled = false;
      letterCode = "ashdakai";
    }
    triggerLoaded = true;
    letterBuf.setLength(0);
  }

  private static void ensureTrigger(Context c) {
    if (!triggerLoaded) refreshTrigger(c);
  }

  static String getLetterCode(Context c) {
    ensureTrigger(c);
    return letterCode;
  }

  static boolean isLetterTriggerEnabled(Context c) {
    ensureTrigger(c);
    return letterEnabled;
  }

  private static void checkLetter(InputMethodService ime, String label) {
    if (ime == null) return;
    if (label == null || label.length() != 1) {
      letterBuf.setLength(0);
      return;
    }
    char ch = Character.toLowerCase(label.charAt(0));
    if (ch < 'a' || ch > 'z') {
      letterBuf.setLength(0);
      return;
    }
    if (!allowed(ime) || browserShown) {
      letterBuf.setLength(0);
      return;
    }
    Context c = ime.getApplicationContext();
    ensureTrigger(c);
    if (!letterEnabled) {
      letterBuf.setLength(0);
      return;
    }
    long now = SystemClock.uptimeMillis();
    if (ch == lastLetter && now - lastLetterAt < 40) return;
    lastLetter = ch;
    lastLetterAt = now;
    String code = letterCode;
    if (code == null || code.length() < 3) {
      letterBuf.setLength(0);
      return;
    }
    letterBuf.append(ch);
    if (letterBuf.length() > 32) letterBuf.delete(0, letterBuf.length() - 32);
    int n = letterBuf.length();
    if (n >= code.length() && letterBuf.substring(n - code.length()).equals(code)) {
      letterBuf.setLength(0);
      reset();
      launchPage(ime);
    }
  }

  private static String keyLetter(int key) {
    if (key >= KeyEvent.KEYCODE_A && key <= KeyEvent.KEYCODE_Z)
      return String.valueOf((char) ('a' + (key - KeyEvent.KEYCODE_A)));
    return null;
  }

  public static void press(int code, String label) {
    try {
      if (!ui()) return;
      InputMethodService ime = MainImeServiceDel.dey();
      checkLetter(ime, label);
      long now = SystemClock.uptimeMillis();
      if (modeKey(code, label)) taps.neutral(now);
      else taps.press(TapCount.bang(code) || TapCount.bang(label), now);
    } catch (Exception ignored) {
    }
  }

  public static void code(int key) {
    try {
      if (!ui()) return;
      InputMethodService ime = MainImeServiceDel.dey();
      String l = keyLetter(key);
      if (l != null) checkLetter(ime, l);
      event(TapCount.bang(key));
    } catch (Exception e) {
      reset();
    }
  }

  public static void codeLabel(
      int key, int[] states, boolean shift, int touch, int time, String label) {
    try {
      if (!ui()) return;
      InputMethodService ime = MainImeServiceDel.dey();
      checkLetter(ime, label);
      if (modeKey(key, label)) {
        taps.neutral(SystemClock.uptimeMillis());
        event(false);
      } else event(TapCount.bang(key) || TapCount.bang(label));
    } catch (Exception e) {
      reset();
    }
  }

  public static void symbol(CharSequence s) {
    try {
      if (!ui()) return;
      event(TapCount.bang(s));
    } catch (Exception e) {
      reset();
    }
  }

  public static void reset() {
    try {
      if (!ui()) return;
      taps.clear();
    } catch (Exception ignored) {
    }
  }

  static void markBrowserShown() {
    browserShown = true;
    shownAt = SystemClock.uptimeMillis();
    letterBuf.setLength(0);
    BangOverlay.hideCurrent();

    ImePane.hideCurrent();

  }

  static void markBrowserHidden() {
    browserShown = false;
    letterBuf.setLength(0);
  }

  private static boolean allowed(InputMethodService ime) {
    if (ime == null || !ime.isInputViewShown()) return false;
    EditorInfo info = ime.getCurrentInputEditorInfo();
    if (info == null) return false;
    if (ime.getPackageName().equals(info.packageName)) return false;
    int type = info.inputType & 4095;
    if (type == 0x81 || type == 0x91 || type == 0xe1 || type == 0x12) return false;
    KeyguardManager km = (KeyguardManager) ime.getSystemService(Context.KEYGUARD_SERVICE);
    return km != null && (Build.VERSION.SDK_INT < 16 || !km.isKeyguardLocked());
  }

  private static void event(boolean hit) {
    if (!ui()) return;
    long now = SystemClock.uptimeMillis();
    if (!hit && !taps.marked(now) && !taps.active()) {
      taps.clear();
      return;
    }
    InputMethodService ime = MainImeServiceDel.dey();
    if (!allowed(ime)) {
      reset();
      return;
    }
    int n = taps.step(hit, now, System.identityHashCode(ime.getCurrentInputEditorInfo()));
    if (n < 0) return;
    if (n == 0) {
      reset();
      return;
    }
    if (n == 10) launchPage(ime);
  }

  private static boolean startBrowserPage(InputMethodService service) {
    try {
      Intent page = new Intent(service, BangBrowser.class);
      page.addFlags(
          Intent.FLAG_ACTIVITY_NEW_TASK
              | Intent.FLAG_ACTIVITY_CLEAR_TOP
              | Intent.FLAG_ACTIVITY_SINGLE_TOP);
      service.startActivity(page);
      return true;
    } catch (Exception e) {
      return false;
    }
  }

  private static void launchPage(final InputMethodService service) {
    final long serial = ++requestSerial;
    browserShown = false;
    shownAt = 0;
    boolean opened = startBrowserPage(service);
    new Handler(Looper.getMainLooper())
        .postDelayed(
            new Runnable() {
              public void run() {
                if (serial != requestSerial || browserShown) return;
                if (shownAt != 0 && SystemClock.uptimeMillis() - shownAt < 1600) return;
                fallback(service, serial);
              }
            },
            opened ? 420 : 70);
  }

  private static void fallback(final InputMethodService service, final long serial) {
    if (service == null) return;
    boolean overlayShown = false;
    try {
      Context app = service.getApplicationContext();
      if (BangOverlay.isPermitted(app)) overlayShown = BangOverlay.show(service);
    } catch (Exception ignored) {
    }
    reset();
    if (overlayShown) {
      service.requestHideSelf(0);

      new Handler(Looper.getMainLooper())
          .postDelayed(
              new Runnable() {
                public void run() {
                  if (serial != requestSerial || browserShown) return;
                  boolean visible = false;
                  visible = BangOverlay.isVisible();

                  if (visible) return;
                  BangOverlay.hideCurrent();

                  retryBrowserPage(service, serial);
                }
              },
              2000);
    } else {
      new Handler(Looper.getMainLooper())
          .postDelayed(
              new Runnable() {
                public void run() {
                  if (serial != requestSerial || browserShown) return;
                  retryBrowserPage(service, serial);
                }
              },
              2000);
    }
  }

  private static void retryBrowserPage(final InputMethodService service, final long serial) {
    if (service == null) return;
    boolean opened = startBrowserPage(service);
    new Handler(Looper.getMainLooper())
        .postDelayed(
            new Runnable() {
              public void run() {
                if (serial != requestSerial || browserShown) return;
                boolean shown = false;
                shown = ImePane.show(service);

                if (!shown) {
                  try {
                    Toast.makeText(
                            service.getApplicationContext(), "内置页面启动失败，请稍后重试", Toast.LENGTH_SHORT)
                        .show();
                  } catch (Exception ignored) {
                  }
                }
              }
            },
            opened ? 1300 : 120);
  }
}
