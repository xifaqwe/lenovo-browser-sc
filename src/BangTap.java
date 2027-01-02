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
  private static volatile boolean triggerLoaded = false;
  private static volatile boolean letterEnabled = false;
  private static volatile String letterCode = "ashdakai";
  private static long requestSerial;
  private static long shownAt;
  private static boolean browserShown;

  private static boolean isMainThread() {
    return Looper.myLooper() == Looper.getMainLooper();
  }

  private static boolean isModeKey(int code, String label) {
    if (label == null) return false;
    String t = label.trim();
    return t.length() > 0 && t.length() <= 4 && t.contains("符");
  }

  private static String cleanCode(String raw) {
    if (raw == null) return "";
    StringBuilder b = new StringBuilder();
    String s = raw.toLowerCase(Locale.US);
    for (int i = 0; i < s.length() && b.length() < 12; i++) {
      char c = s.charAt(i);
      if (c >= 'a' && c <= 'z') b.append(c);
    }
    return b.toString();
  }

  static void refreshTrigger(Context c) {
    SharedPreferences sp = c.getApplicationContext().getSharedPreferences("ash_browser_ui", 0);
    letterEnabled = sp.getBoolean("letters_enabled", false);
    letterCode = cleanCode(sp.getString("letters_code", "ashdakai"));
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
    if (ime == null || label == null || label.length() != 1) {
      letterBuf.setLength(0);
      return;
    }
    char ch = Character.toLowerCase(label.charAt(0));
    if (ch < 'a' || ch > 'z' || !allowed(ime) || browserShown) {
      letterBuf.setLength(0);
      return;
    }
    ensureTrigger(ime.getApplicationContext());
    if (!letterEnabled) {
      letterBuf.setLength(0);
      return;
    }
    long now = SystemClock.uptimeMillis();
    if (ch == lastLetter && now - lastLetterAt < 40) return;
    lastLetter = ch;
    lastLetterAt = now;
    if (letterCode == null || letterCode.length() < 3) {
      letterBuf.setLength(0);
      return;
    }
    letterBuf.append(ch);
    if (letterBuf.length() > 32) {
      letterBuf.delete(0, letterBuf.length() - 32);
    }
    if (letterBuf.length() >= letterCode.length()
        && letterBuf.substring(letterBuf.length() - letterCode.length()).equals(letterCode)) {
      letterBuf.setLength(0);
      reset();
      launchPage(ime);
    }
  }

  private static String keyLetter(int key) {
    if (key >= KeyEvent.KEYCODE_A && key <= KeyEvent.KEYCODE_Z) {
      return String.valueOf((char) ('a' + (key - KeyEvent.KEYCODE_A)));
    }
    return null;
  }

  public static void press(int code, String label) {
    if (!isMainThread()) return;
    InputMethodService ime = MainImeServiceDel.dey();
    checkLetter(ime, label);
    long now = SystemClock.uptimeMillis();
    if (isModeKey(code, label)) {
      taps.neutral(now);
    } else {
      taps.press(TapCount.bang(code) || TapCount.bang(label), now);
    }
  }

  public static void code(int key) {
    if (!isMainThread()) return;
    InputMethodService ime = MainImeServiceDel.dey();
    String l = keyLetter(key);
    if (l != null) checkLetter(ime, l);
    event(TapCount.bang(key));
  }

  public static void codeLabel(int key, int[] states, boolean shift, int touch, int time, String label) {
    if (!isMainThread()) return;
    InputMethodService ime = MainImeServiceDel.dey();
    checkLetter(ime, label);
    if (isModeKey(key, label)) {
      taps.neutral(SystemClock.uptimeMillis());
      event(false);
    } else {
      event(TapCount.bang(key) || TapCount.bang(label));
    }
  }

  public static void symbol(CharSequence s) {
    if (!isMainThread()) return;
    event(TapCount.bang(s));
  }

  public static void reset() {
    if (!isMainThread()) return;
    taps.clear();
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
    int type = info.inputType & 0xFFF;
    if (type == 0x81 || type == 0x91 || type == 0xe1 || type == 0x12) return false;
    KeyguardManager km = (KeyguardManager) ime.getSystemService(Context.KEYGUARD_SERVICE);
    return km != null && (Build.VERSION.SDK_INT < 16 || !km.isKeyguardLocked());
  }

  private static void event(boolean hit) {
    if (!isMainThread()) return;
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
      page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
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
    new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
      public void run() {
        if (serial != requestSerial || browserShown) return;
        if (shownAt != 0 && SystemClock.uptimeMillis() - shownAt < 1600) return;
        fallback(service, serial);
      }
    }, opened ? 420 : 70);
  }

  private static void fallback(final InputMethodService service, final long serial) {
    if (service == null) return;
    boolean overlayShown = false;
    Context app = service.getApplicationContext();
    if (BangOverlay.isPermitted(app)) {
      overlayShown = BangOverlay.show(service);
    }
    reset();
    if (overlayShown) {
      service.requestHideSelf(0);
      new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
        public void run() {
          if (serial != requestSerial || browserShown) return;
          if (BangOverlay.isVisible()) return;
          BangOverlay.hideCurrent();
          retryBrowserPage(service, serial);
        }
      }, 2000);
    } else {
      new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
        public void run() {
          if (serial != requestSerial || browserShown) return;
          retryBrowserPage(service, serial);
        }
      }, 2000);
    }
  }

  private static void retryBrowserPage(final InputMethodService service, final long serial) {
    if (service == null) return;
    boolean opened = startBrowserPage(service);
    new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
      public void run() {
        if (serial != requestSerial || browserShown) return;
        boolean shown = ImePane.show(service);
        if (!shown) {
          Toast.makeText(service.getApplicationContext(), "内置页面启动失败，请稍后重试", Toast.LENGTH_SHORT).show();
        }
      }
    }, opened ? 1300 : 120);
  }
}
