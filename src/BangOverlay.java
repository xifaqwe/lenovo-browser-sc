package com.sohu.inputmethod.sogou;

import android.content.*;
import android.graphics.PixelFormat;
import android.inputmethodservice.InputMethodService;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.lang.ref.WeakReference;

final class OverlayPermission {
  static boolean allowed(Context c) {
    return Settings.canDrawOverlays(c);
  }
}

final class BangOverlay implements BangUi.Host {
  private static WeakReference<BangOverlay> current;
  private final Context app;
  private final WindowManager wm;
  private BangUi ui;
  private View view;
  private boolean closed;

  private BangOverlay(Context application, WindowManager manager) {
    app = application;
    wm = manager;
  }

  static boolean isPermitted(Context app) {
    return Build.VERSION.SDK_INT < 23 || OverlayPermission.allowed(app);
  }

  static boolean show(InputMethodService service) {
    Context application = service.getApplicationContext();
    try {
      if (Build.VERSION.SDK_INT >= 23 && !OverlayPermission.allowed(application)) {
        Toast.makeText(application, "启动页面被系统拦截。请到系统设置中为本输入法开启“显示在其他应用上层”权限后重试", Toast.LENGTH_LONG)
            .show();
        return false;
      }
      BangOverlay old = current == null ? null : current.get();
      if (old != null && !old.closed) {
        old.ui.onNewIntent();
        return true;
      }
      WindowManager manager = (WindowManager) application.getSystemService(Context.WINDOW_SERVICE);
      if (manager == null) return false;
      BangOverlay overlay = new BangOverlay(application, manager);
      overlay.open();
      current = new WeakReference<BangOverlay>(overlay);
      return true;
    } catch (Exception e) {
      try {
        Toast.makeText(application, "悬浮页面启动失败，请允许本输入法“显示在其他应用上层”后重试", Toast.LENGTH_LONG).show();
      } catch (Exception ignored) {
      }
      return false;
    }
  }

  static void hideCurrent() {
    BangOverlay old = current == null ? null : current.get();
    if (old != null)
      try {
        old.close();
      } catch (Exception ignored) {
      }
  }

  static boolean isVisible() {
    BangOverlay old = current == null ? null : current.get();
    if (old == null || old.closed || old.view == null) return false;
    try {
      return old.view.isShown()
          && old.view.getWindowToken() != null
          && old.view.getWidth() > 0
          && old.view.getHeight() > 0;
    } catch (Exception e) {
      return false;
    }
  }

  private void open() {
    try {
      Context themed = new ContextThemeWrapper(app, android.R.style.Theme_Holo_Light_NoActionBar);
      ui = new BangUi(themed, this);
      view = ui.build();
      int type =
          Build.VERSION.SDK_INT >= 26
              ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
              : WindowManager.LayoutParams.TYPE_PHONE;
      int flags = WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
      WindowManager.LayoutParams lp =
          new WindowManager.LayoutParams(
              WindowManager.LayoutParams.MATCH_PARENT,
              WindowManager.LayoutParams.MATCH_PARENT,
              type,
              flags,
              PixelFormat.TRANSLUCENT);
      lp.gravity = Gravity.TOP | Gravity.START;
      lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
      lp.packageName = app.getPackageName();
      wm.addView(view, lp);
      ui.resume();
    } catch (Exception e) {
      if (ui != null) {
        ui.destroy();
        ui = null;
      }
      view = null;
      throw new RuntimeException(e);
    }
  }

  public void close() {
    if (closed) return;
    closed = true;
    try {
      if (view != null && wm != null) wm.removeViewImmediate(view);
    } catch (Exception ignored) {
    }
    view = null;
    if (ui != null) {
      ui.destroy();

      ui = null;
    }
    BangOverlay old = current == null ? null : current.get();
    if (old == this) current = null;
  }
}
