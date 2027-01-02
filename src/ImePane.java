package com.sohu.inputmethod.sogou;

import android.content.Context;
import android.inputmethodservice.InputMethodService;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.lang.ref.WeakReference;

final class ImePane implements BangUi.Host {
  private static WeakReference<ImePane> current;
  private final InputMethodService service;
  private final Context themed;
  private BangUi ui;
  private View view;
  private ViewGroup decor;
  private boolean closed;
  private int hiddenChecks;
  private final Handler main = new Handler(Looper.getMainLooper());

  private ImePane(InputMethodService s) {
    service = s;
    themed = new ContextThemeWrapper(s, android.R.style.Theme_Holo_Light_NoActionBar);
  }

  static boolean show(InputMethodService service) {
    try {
      ImePane old = current == null ? null : current.get();
      if (old != null && !old.closed) {
        old.ui.onNewIntent();
        return true;
      }
      ImePane pane = new ImePane(service);
      pane.open();
      current = new WeakReference<ImePane>(pane);
      return true;
    } catch (Exception e) {
      return false;
    }
  }

  static void hideCurrent() {
    ImePane old = current == null ? null : current.get();
    if (old != null)
      try {
        old.close();
      } catch (Exception ignored) {
      }
  }

  private void open() {
    try {
      ViewGroup d = (ViewGroup) service.getWindow().getWindow().getDecorView();
      decor = d;
      ui = new BangUi(themed, this, true);
      view = ui.build();
      int screenH = service.getResources().getDisplayMetrics().heightPixels;
      FrameLayout.LayoutParams lp =
          new FrameLayout.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT, screenH, Gravity.TOP | Gravity.START);
      decor.addView(view, lp);
      ui.resume();
      scheduleWatch();
    } catch (Exception e) {
      if (ui != null) {
        ui.destroy();
        ui = null;
      }
      view = null;
      throw new RuntimeException(e);
    }
  }

  private void scheduleWatch() {
    main.postDelayed(
        new Runnable() {
          public void run() {
            if (closed || view == null) return;
            try {
              boolean visible = view.isShown() && view.getWindowVisibility() == View.VISIBLE;
              if (!visible) {
                hiddenChecks++;
                if (hiddenChecks >= 2) close();
              } else hiddenChecks = 0;
              if (!closed) main.postDelayed(this, 500);
            } catch (Exception e) {
              close();
            }
          }
        },
        600);
  }

  public void close() {
    if (closed) return;
    closed = true;
    main.removeCallbacksAndMessages(null);
    try {
      if (view != null && decor != null) decor.removeView(view);
    } catch (Exception ignored) {
    }
    view = null;
    if (ui != null) {
      ui.destroy();

      ui = null;
    }
    ImePane old = current == null ? null : current.get();
    if (old == this) current = null;
  }
}
