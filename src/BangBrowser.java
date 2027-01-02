package com.sohu.inputmethod.sogou;

import android.app.*;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.*;
import android.view.*;
import android.widget.*;

public final class BangBrowser extends Activity implements BangUi.Host {
  private BangUi ui;

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    if (Build.VERSION.SDK_INT >= 21) {
      getWindow().setStatusBarColor(0xfff2f2f7);
      getWindow().setNavigationBarColor(0xfff2f2f7);
    }
    if (Build.VERSION.SDK_INT >= 23) {
      int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
      if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
      getWindow().getDecorView().setSystemUiVisibility(flags);
    }
    try {
      ui = new BangUi(this, this);
      setContentView(ui.build());
    } catch (Exception e) {
      ui = null;
      showFallback();
    }
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    if (ui != null) ui.onNewIntent();
  }

  public void close() {
    finish();
  }

  @Override
  public void onBackPressed() {
    if (ui != null && ui.back()) return;
    super.onBackPressed();
  }

  @Override
  protected void onPause() {
    super.onPause();
    if (ui != null) ui.pause();
    BangTap.markBrowserHidden();
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (ui != null) {
      ui.resume();
      BangTap.markBrowserShown();
    }
  }

  @Override
  protected void onDestroy() {
    if (ui != null) {
      ui.destroy();
      ui = null;
    }
    super.onDestroy();
  }

  private void showFallback() {
    float d = getResources().getDisplayMetrics().density;
    int p = Math.round(20 * d);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(p, Math.round(80 * d), p, p);
    root.setBackgroundColor(0xfff2f2f7);
    TextView title = new TextView(this);
    title.setText("浏览器");
    title.setTextSize(22);
    title.setTextColor(0xff1c1c1e);
    title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    root.addView(title);
    TextView msg = new TextView(this);
    msg.setText("网页组件暂时不可用。请在系统设置中确认 Android System WebView 已启用并更新，然后重试。");
    msg.setTextSize(15);
    msg.setTextColor(0xff8e8e93);
    msg.setLineSpacing(0, 1.2f);
    msg.setPadding(0, Math.round(14 * d), 0, Math.round(20 * d));
    root.addView(msg);
    Button close = new Button(this);
    close.setText("完成");
    close.setAllCaps(false);
    close.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            finish();
          }
        });
    root.addView(close, new LinearLayout.LayoutParams(-1, Math.round(48 * d)));
    setContentView(root);
  }
}
