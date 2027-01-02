package com.sohu.inputmethod.sogou;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

final class BangUi {
  interface Host {
    void close();
  }

  private static final String HOME = "https://www.baidu.com/";
  private static final int INK = 0xff1c1c1e,
      SECOND = 0xff8e8e93,
      BLUE = 0xff007aff,
      BG = 0xfff2f2f7,
      FIELD = 0xfff2f2f7,
      LINE = 0xffe5e5ea,
      GREEN = 0xff34c759,
      RED = 0xffff3b30;
  private final Context ctx;
  private final Host host;
  private final boolean imeHosted;
  private FrameLayout root;
  private WebView web;
  private TextView log, link, status, navBack, logToggle, navLog;
  private EditText urlBar;
  private LinearLayout logPanel, logBody;
  private ScrollView logScroll;
  private FrameLayout.LayoutParams logLp;
  private ProgressBar loading;
  private int loads, topHeight, topInset, bottomInset;
  private boolean logOpen = true, logPanelVisible = true, destroyed, shift, numMode;
  private LinearLayout keypad, keyBody;
  private final StringBuilder urlInput = new StringBuilder();
  private HorizontalScrollView candidateScroll;
  private LinearLayout candidateBar;
  private final StringBuilder compose = new StringBuilder();
  private boolean webTyping, literalTyping, selectMode;
  private FrameLayout.LayoutParams webParams;
  private ClipboardManager clipboard;
  private View clipPanel;
  private final ArrayList<String> clipHistory = new ArrayList<String>();
  private View settingsPanel;
  private boolean noImages, desktopSite;
  private String defaultUA;
  private long lastClearCookieAt, lastClearDataAt;
  private static final String DESKTOP_UA =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko)"
          + " Chrome/120.0.0.0 Safari/537.36";
  private LinearLayout proxyPanel, proxyList;
  private TextView proxyStatus, nodesBtn;
  private boolean proxyBusy, updatingSwitch;
  private Switch proxySwitch;
  private View connectionFlash;
  private int flashToken;
  private final ArrayDeque<Entry> events = new ArrayDeque<Entry>();
  private final Handler main = new Handler(Looper.getMainLooper());
  private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.US);

  private static final class Entry {
    final String time, message;
    final int color;

    Entry(String t, String m, int c) {
      time = t;
      message = m;
      color = c;
    }
  }

  BangUi(Context context, Host owner) {
    this(context, owner, false);
  }

  BangUi(Context context, Host owner, boolean hosted) {
    ctx = context;
    host = owner;
    imeHosted = hosted;
    try {
      clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
      loadClipHistory();
    } catch (Exception ignored) {
    }
  }

  private int dp(float n) {
    return Math.round(ctx.getResources().getDisplayMetrics().density * n);
  }

  private Typeface font(String family, int style) {
    try {
      return Typeface.create(family, style);
    } catch (Exception e) {
      return Typeface.DEFAULT;
    }
  }

  private GradientDrawable round(int fill, int stroke, int radius) {
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(fill);
    bg.setCornerRadius(dp(radius));
    if (stroke != 0) bg.setStroke(dp(1), stroke);
    return bg;
  }

  private String host(String address) {
    try {
      Uri p = Uri.parse(address);
      String h = p.getHost();
      return h == null ? "无域名" : h;
    } catch (Exception e) {
      return "无法解析";
    }
  }

  private TextView label(String text, int size, int color, boolean medium) {
    TextView t = new TextView(ctx);
    t.setText(text);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setTypeface(font(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
    return t;
  }

  private TextView navButton(String text, int color, int size) {
    TextView b = label(text, size, color, false);
    b.setGravity(Gravity.CENTER);
    b.setClickable(true);
    b.setFocusable(true);
    b.setPadding(dp(8), 0, dp(8), 0);
    b.setBackgroundColor(0x00000000);
    return b;
  }

  private void note(String message) {
    if (destroyed || log == null) return;
    int color = INK;
    if (message.indexOf("错误") >= 0
        || message.indexOf("失败") >= 0
        || message.indexOf("不支持") >= 0
        || message.indexOf("拦截") >= 0
        || message.indexOf("未通过") >= 0) color = RED;
    else if (message.equals("加载完成")) color = GREEN;
    events.addLast(new Entry(clock.format(new Date()), message, color));
    while (events.size() > 48) events.removeFirst();
    if (logPanelVisible) rebuildLog();
  }

  private boolean logPref() {
    try {
      return ctx.getSharedPreferences("ash_browser_ui", 0).getBoolean("show_log", true);
    } catch (Exception e) {
      return true;
    }
  }

  private void setLogVisible(boolean show) {
    logPanelVisible = show;
    try {
      ctx.getSharedPreferences("ash_browser_ui", 0).edit().putBoolean("show_log", show).apply();
    } catch (Exception ignored) {
    }
    if (logPanel != null) logPanel.setVisibility(show ? View.VISIBLE : View.GONE);
    if (navLog != null) navLog.setTextColor(show ? BLUE : 0xffc7c7cc);
    if (show) rebuildLog();
  }

  private void rebuildLog() {
    if (log == null || destroyed) return;
    SpannableStringBuilder sb = new SpannableStringBuilder();
    for (Entry e : events) {
      int s = sb.length();
      sb.append(e.time).append("   ");
      sb.setSpan(new ForegroundColorSpan(SECOND), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      s = sb.length();
      sb.append(e.message).append('\n');
      sb.setSpan(
          new ForegroundColorSpan(e.color), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    log.setText(sb);
    final ScrollView sc = logScroll;
    if (sc != null)
      sc.post(
          new Runnable() {
            public void run() {
              sc.fullScroll(View.FOCUS_DOWN);

            }
          });
  }

  static String normalizeUrl(String raw) {
    String s = raw == null ? "" : raw.trim();
    if (s.length() == 0) return null;
    if (s.indexOf("://") < 0) s = "https://" + s;
    Uri u;
    try {
      u = Uri.parse(s);
    } catch (Exception e) {
      return null;
    }
    String scheme = u.getScheme();
    if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")))
      return null;
    String h = u.getHost();
    if (h == null || h.length() == 0) return null;
    return s;
  }

  private void hideIme() {
    try {
      InputMethodManager imm =
          (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
      if (imm != null)
        imm.hideSoftInputFromWindow((urlBar != null ? urlBar : root).getWindowToken(), 0);
    } catch (Exception ignored) {
    }
  }

  private void flushCookies() {
    CookieManager.getInstance().flush();

  }

  private final class MiniInputBridge {
    @android.webkit.JavascriptInterface
    public void focused(final String type) {
      main.post(
          new Runnable() {
            public void run() {
              openWebKeyboard(type);
            }
          });
    }

    @android.webkit.JavascriptInterface
    public void dismiss() {
      main.post(
          new Runnable() {
            public void run() {
              hideKeypad();
            }
          });
    }

    @android.webkit.JavascriptInterface
    public void clipboard(final String text, final String action) {
      main.post(
          new Runnable() {
            public void run() {
              handleClipResult(text, action);
            }
          });
    }
  }

  private static String inputHook;

  private void installInputHook() {
    if (destroyed || web == null) return;
    try {
      if (inputHook == null) {
        InputStream in = ctx.getAssets().open("input_hook.js");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        inputHook = new String(out.toByteArray(), "UTF-8");
      }
      if (Build.VERSION.SDK_INT >= 19) web.evaluateJavascript(inputHook, null);
      else web.loadUrl("javascript:" + inputHook);
    } catch (Exception ignored) {
    }
  }

  private void js(String code) {
    if (destroyed || web == null) return;
    try {
      if (Build.VERSION.SDK_INT >= 19) web.evaluateJavascript(code, null);
      else web.loadUrl("javascript:" + code);
    } catch (Exception ignored) {
    }
  }

  private int inset(String name) {
    try {
      int id = ctx.getResources().getIdentifier(name, "dimen", "android");
      return id > 0 ? ctx.getResources().getDimensionPixelSize(id) : 0;
    } catch (Exception e) {
      return 0;
    }
  }

  private void updateNav() {
    if (navBack == null) return;
    boolean can = false;
    try {
      can = web != null && web.canGoBack();
    } catch (Exception ignored) {
    }
    navBack.setEnabled(can);
    navBack.setTextColor(can ? BLUE : 0xffc7c7cc);
  }

  View build() {
    root =
        new FrameLayout(ctx) {
          @Override
          public boolean dispatchKeyEvent(KeyEvent e) {
            if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
              if (e.getAction() == KeyEvent.ACTION_UP) {
                if (back()) return true;
                host.close();
              }
              return true;
            }
            return super.dispatchKeyEvent(e);
          }
        };
    root.setBackgroundColor(BG);
    if (imeHosted) {
      topInset = inset("status_bar_height");
      bottomInset = inset("navigation_bar_height");
      if (topInset > 0 || bottomInset > 0) root.setPadding(0, topInset, 0, bottomInset);
    }
    web = new WebView(ctx);
    web.setBackgroundColor(0xffffffff);
    if (Build.VERSION.SDK_INT >= 19) web.getSettings().setMediaPlaybackRequiresUserGesture(true);

    web.addJavascriptInterface(new MiniInputBridge(), "MiniKeyboard");

    try {
      CookieManager cm = CookieManager.getInstance();
      cm.setAcceptCookie(true);
      if (Build.VERSION.SDK_INT >= 21) cm.setAcceptThirdPartyCookies(web, true);
    } catch (Exception ignored) {
    }
    WebSettings ws = web.getSettings();
    ws.setJavaScriptEnabled(true);
    ws.setDomStorageEnabled(true);
    ws.setLoadWithOverviewMode(true);
    ws.setUseWideViewPort(true);
    ws.setBuiltInZoomControls(true);
    ws.setDisplayZoomControls(false);
    ws.setAllowFileAccess(false);
    ws.setAllowContentAccess(false);
    try {
      defaultUA = ws.getUserAgentString();
      noImages = prefBool("no_image", false);
      desktopSite = prefBool("desktop_site", false);
      ws.setBlockNetworkImage(noImages);
      if (desktopSite) ws.setUserAgentString(DESKTOP_UA);
    } catch (Exception ignored) {
    }
    web.setWebViewClient(
        new WebViewClientExt(
            new WebViewClientExt.Callbacks() {
              public boolean web(Uri u) {
                String scheme = u.getScheme();
                if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                  return false;
                note("拦截非网页协议");
                return true;
              }

              public void started(String address) {
                if (destroyed || loading == null) return;
                loading.setVisibility(View.VISIBLE);
                status.setText("正在加载");
                link.setText(host(address));
                if (urlBar != null && !urlBar.hasFocus()) urlBar.setText(address);
                note("开始加载  " + host(address));
                updateNav();
              }

              public void finished() {
                if (destroyed || loading == null) return;
                loading.setVisibility(View.GONE);
                status.setText("加载完成");
                note("加载完成");
                updateNav();
                flushCookies();
                installInputHook();
              }

              public void error(int code) {
                if (destroyed || loading == null) return;
                loading.setVisibility(View.GONE);
                status.setText("加载失败");
                note(
                    "加载错误  "
                        + (code == WebViewClient.ERROR_HOST_LOOKUP
                            ? "域名解析失败"
                            : code == WebViewClient.ERROR_CONNECT ? "无法连接" : "网络错误 " + code));
              }

              public void http(int code) {
                note("主页面 HTTP " + code);
              }

              public void ssl() {
                if (destroyed || loading == null) return;
                loading.setVisibility(View.GONE);
                status.setText("证书校验未通过");
                note("证书校验未通过，已取消加载");
              }
            }));
    web.setWebChromeClient(
        new WebChromeClient() {
          @Override
          public void onProgressChanged(WebView v, int progress) {
            if (destroyed || loading == null) return;
            if (progress < 100 && loading.getVisibility() != View.VISIBLE) {
              loading.setVisibility(View.VISIBLE);
              status.setText("加载 " + progress + "%");
            }
          }
        });
    // 白底导航栏与地址栏
    LinearLayout top = new LinearLayout(ctx);
    top.setOrientation(LinearLayout.VERTICAL);
    top.setBackgroundColor(0xffffffff);
    FrameLayout nav = new FrameLayout(ctx);
    navBack = navButton("‹ 返回", BLUE, 16);
    navBack.setContentDescription("返回上一页");
    FrameLayout.LayoutParams backLp =
        new FrameLayout.LayoutParams(-2, dp(44), Gravity.START | Gravity.CENTER_VERTICAL);
    backLp.leftMargin = dp(4);
    nav.addView(navBack, backLp);
    navBack.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            back();
          }
        });
    TextView title = label("浏览器 ⚙", 16, INK, true);
    title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    title.setTextIsSelectable(false);
    title.setClickable(true);
    title.setFocusable(false);
    title.setContentDescription("打开浏览器设置");
    title.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            openSettingsPanel();
          }
        });
    FrameLayout.LayoutParams titleLp =
        new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL);
    titleLp.leftMargin = dp(54);
    nav.addView(title, titleLp);
    navLog = navButton("日志", BLUE, 14);
    navLog.setContentDescription("显示或隐藏页面日志悬浮窗");
    FrameLayout.LayoutParams logLpBtn =
        new FrameLayout.LayoutParams(-2, dp(44), Gravity.END | Gravity.CENTER_VERTICAL);
    logLpBtn.rightMargin = dp(120);
    nav.addView(navLog, logLpBtn);
    navLog.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            setLogVisible(!logPanelVisible);
          }
        });
    nodesBtn = navButton("代理", BLUE, 14);
    nodesBtn.setContentDescription("浏览器代理开关和节点");
    FrameLayout.LayoutParams nodeLp =
        new FrameLayout.LayoutParams(-2, dp(44), Gravity.END | Gravity.CENTER_VERTICAL);
    nodeLp.rightMargin = dp(62);
    nav.addView(nodesBtn, nodeLp);
    nodesBtn.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            toggleProxyPanel();
          }
        });
    TextView done = navButton("完成", BLUE, 16);
    done.setContentDescription("关闭");
    FrameLayout.LayoutParams doneLp =
        new FrameLayout.LayoutParams(-2, dp(44), Gravity.END | Gravity.CENTER_VERTICAL);
    doneLp.rightMargin = dp(4);
    nav.addView(done, doneLp);
    done.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            host.close();
          }
        });
    top.addView(nav, new LinearLayout.LayoutParams(-1, dp(44)));
    LinearLayout address = new LinearLayout(ctx);
    address.setOrientation(LinearLayout.HORIZONTAL);
    address.setGravity(Gravity.CENTER_VERTICAL);
    address.setBackgroundDrawable(round(FIELD, 0, 10));
    urlBar = new EditText(ctx);
    urlBar.setSingleLine(true);
    urlBar.setTextSize(15);
    urlBar.setTextColor(INK);
    urlBar.setHintTextColor(SECOND);
    urlBar.setHint("输入网址");
    urlBar.setTypeface(font("sans-serif", Typeface.NORMAL));
    urlBar.setInputType(InputType.TYPE_NULL);
    urlBar.setFocusable(false);
    urlBar.setFocusableInTouchMode(false);
    urlBar.setCursorVisible(false);
    urlBar.setClickable(true);
    urlBar.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            openUrlKeyboard();
          }
        });
    urlBar.setBackgroundColor(0x00000000);
    urlBar.setPadding(dp(12), 0, dp(4), 0);
    address.addView(urlBar, new LinearLayout.LayoutParams(0, dp(36), 1));
    TextView go = navButton("前往", BLUE, 15);
    address.addView(go, new LinearLayout.LayoutParams(dp(52), dp(36)));
    go.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            navigate();
          }
        });
    LinearLayout.LayoutParams addrLp = new LinearLayout.LayoutParams(-1, dp(36));
    addrLp.leftMargin = dp(12);
    addrLp.rightMargin = dp(12);
    addrLp.bottomMargin = dp(8);
    top.addView(address, addrLp);
    View divider = new View(ctx);
    divider.setBackgroundColor(LINE);
    top.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
    topHeight = dp(44) + dp(36) + dp(8) + dp(1);
    root.addView(top, new FrameLayout.LayoutParams(-1, topHeight, Gravity.TOP | Gravity.START));
    webParams = new FrameLayout.LayoutParams(-1, -1);
    webParams.topMargin = topHeight;
    root.addView(web, webParams);
    // 悬浮活动记录：白色圆角卡片，可拖动、可收起
    logPanel = new LinearLayout(ctx);
    logPanel.setOrientation(LinearLayout.VERTICAL);
    logPanel.setBackgroundDrawable(round(0xf7ffffff, LINE, 18));
    if (Build.VERSION.SDK_INT >= 21) logPanel.setElevation(dp(10));
    LinearLayout header = new LinearLayout(ctx);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPadding(dp(14), 0, dp(4), 0);
    header.setOnTouchListener(
        new View.OnTouchListener() {
          float downX, downY, startX, startY;

          public boolean onTouch(View v, MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
              downX = e.getRawX();
              downY = e.getRawY();
              startX = logPanel.getX();
              startY = logPanel.getY();
              return true;
            }
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
              int maxX = Math.max(0, root.getWidth() - logPanel.getWidth()),
                  maxY = Math.max(0, root.getHeight() - logPanel.getHeight());
              logPanel.setX(Math.max(0, Math.min(startX + e.getRawX() - downX, maxX)));
              logPanel.setY(Math.max(0, Math.min(startY + e.getRawY() - downY, maxY)));
              return true;
            }
            return false;
          }
        });
    TextView caption = label("页面日志", 13, INK, true);
    caption.setTextIsSelectable(false);
    header.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
    logToggle = navButton("收起", BLUE, 13);
    header.addView(logToggle, new LinearLayout.LayoutParams(-2, dp(36)));
    logToggle.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            setLogVisible(false);
          }
        });
    logPanel.addView(header, new LinearLayout.LayoutParams(-1, dp(38)));
    logBody = new LinearLayout(ctx);
    logBody.setOrientation(LinearLayout.VERTICAL);
    logBody.setPadding(dp(14), 0, dp(14), dp(12));
    LinearLayout row = new LinearLayout(ctx);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.addView(label("页面", 12, SECOND, false));
    link = label("—", 12, INK, false);
    link.setSingleLine(true);
    link.setEllipsize(android.text.TextUtils.TruncateAt.END);
    link.setPadding(dp(8), 0, dp(8), 0);
    row.addView(link, new LinearLayout.LayoutParams(0, -2, 1));
    loading = new ProgressBar(ctx, null, android.R.attr.progressBarStyleSmall);
    loading.setVisibility(View.GONE);
    try {
      loading.getIndeterminateDrawable().setColorFilter(BLUE, PorterDuff.Mode.SRC_IN);
    } catch (Exception ignored) {
    }
    row.addView(loading, new LinearLayout.LayoutParams(dp(16), dp(16)));
    status = label("就绪", 11, SECOND, false);
    status.setPadding(dp(6), 0, 0, 0);
    row.addView(status);
    logBody.addView(row);
    TextView hint = label("仅记录时间、域名和加载状态，不保存输入内容或完整网址。", 11, SECOND, false);
    hint.setLineSpacing(0, 1.18f);
    hint.setPadding(0, dp(4), 0, dp(6));
    logBody.addView(hint);
    logScroll = new ScrollView(ctx);
    logScroll.setBackgroundDrawable(round(FIELD, 0, 10));
    logScroll.setFillViewport(true);
    logScroll.setPadding(dp(10), dp(7), dp(10), dp(7));
    logScroll.setVerticalScrollBarEnabled(false);
    log = new TextView(ctx);
    log.setTextSize(11);
    log.setTypeface(font("sans-serif", Typeface.NORMAL));
    log.setLineSpacing(0, 1.2f);
    log.setTextIsSelectable(false);
    logScroll.addView(log, new ScrollView.LayoutParams(-1, -2));
    logBody.addView(logScroll, new LinearLayout.LayoutParams(-1, dp(92)));
    logPanel.addView(logBody, new LinearLayout.LayoutParams(-1, -2));
    logLp = new FrameLayout.LayoutParams(dp(242), -2, Gravity.TOP | Gravity.START);
    root.addView(logPanel, logLp);
    logPanel.setX(dp(10));
    logPanel.setY(dp(100) + topInset);
    logPanelVisible = logPref();
    if (!logPanelVisible) logPanel.setVisibility(View.GONE);
    if (navLog != null) navLog.setTextColor(logPanelVisible ? BLUE : 0xffc7c7cc);
    urlBar.setText(HOME);
    updateNav();
    updateProxyButton();
    note("可用感叹号快捷键，或在“符”面板中连续点感叹号 10 下进入");
    keypad = new LinearLayout(ctx);
    keypad.setOrientation(LinearLayout.VERTICAL);
    keypad.setClickable(true);
    keypad.setBackgroundDrawable(round(0xffd1d3d9, 0, 0));
    keypad.setVisibility(View.GONE);
    candidateScroll = new HorizontalScrollView(ctx);
    candidateScroll.setHorizontalScrollBarEnabled(false);
    candidateScroll.setFillViewport(true);
    candidateScroll.setVisibility(View.GONE);
    candidateScroll.setBackgroundColor(0xfff2f3f5);
    candidateBar = new LinearLayout(ctx);
    candidateBar.setOrientation(LinearLayout.HORIZONTAL);
    candidateBar.setGravity(Gravity.CENTER_VERTICAL);
    candidateBar.setPadding(dp(5), 0, dp(5), 0);
    candidateScroll.addView(candidateBar, new ViewGroup.LayoutParams(-2, dp(42)));
    keypad.addView(candidateScroll, new LinearLayout.LayoutParams(-1, dp(42)));
    keyBody = new LinearLayout(ctx);
    keyBody.setOrientation(LinearLayout.VERTICAL);
    keypad.addView(keyBody, new LinearLayout.LayoutParams(-1, -2));
    root.addView(keypad, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START));
    keypad.addOnLayoutChangeListener(
        new View.OnLayoutChangeListener() {
          public void onLayoutChange(
              View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
            applyKeyboardInset();
          }
        });
    ProxyManager.acquire();
    main.post(
        new Runnable() {
          public void run() {
            startBrowser();
          }
        });
    maybeShowIntro();
    return root;
  }

  private void applyKeyboardInset() {
    try {
      if (web == null || webParams == null || keypad == null) return;
      int h = keypad.getVisibility() == View.VISIBLE ? keypad.getHeight() : 0;
      if (webParams.bottomMargin != h) {
        webParams.bottomMargin = h;
        web.requestLayout();
      }
    } catch (Exception ignored) {
    }
  }

  private void openUrlKeyboard() {
    if (keypad == null || destroyed) return;
    webTyping = false;
    selectMode = false;
    compose.setLength(0);
    urlInput.setLength(0);
    urlInput.append(urlBar.getText());
    closeClipPanel();
    keypad.setVisibility(View.VISIBLE);
    rebuildKeyboard();
    updateCandidates();
    keypad.post(
        new Runnable() {
          public void run() {
            applyKeyboardInset();
          }
        });
  }

  private void openWebKeyboard(String type) {
    if (keypad == null || destroyed) return;
    String t = type == null ? "text" : type.toLowerCase(Locale.US);
    literalTyping =
        t.equals("password")
            || t.equals("email")
            || t.equals("number")
            || t.equals("tel")
            || t.equals("url");
    webTyping = true;
    shift = false;
    numMode = literalTyping && t.equals("number");
    compose.setLength(0);
    selectMode = false;
    closeClipPanel();
    keypad.setVisibility(View.VISIBLE);
    rebuildKeyboard();
    updateCandidates();
    keypad.post(
        new Runnable() {
          public void run() {
            applyKeyboardInset();
          }
        });
  }

  private void hideKeypad() {
    if (keypad != null) keypad.setVisibility(View.GONE);
    compose.setLength(0);
    webTyping = false;
    selectMode = false;
    closeClipPanel();
    applyKeyboardInset();
  }

  private void startBrowser() {
    if (destroyed) return;
    status.setText(ProxyManager.isEnabled(ctx) ? "正在连接代理" : "正在准备网络");
    loading.setVisibility(View.VISIBLE);
    ProxyManager.prepare(
        ctx,
        new ProxyManager.Result() {
          public void ready(final boolean ok, final String message) {
            main.post(
                new Runnable() {
                  public void run() {
                    if (destroyed) return;
                    if (!ok) {
                      loading.setVisibility(View.GONE);
                      status.setText("代理未就绪");
                      note(message);
                      updateProxyButton();
                      return;
                    }
                    boolean on = ProxyManager.isEnabled(ctx);
                    status.setText(on ? "经代理" : "就绪");
                    note(message);
                    updateProxyButton();
                    loadUrl(HOME, "打开首页");
                  }
                });
          }
        });
  }

  private void updateProxyButton() {
    if (nodesBtn == null) return;
    boolean on = ProxyManager.isEnabled(ctx);
    nodesBtn.setText(on ? "代理●" : "代理");
    nodesBtn.setTextColor(on ? GREEN : BLUE);
  }

  private void applySelectedNode() {
    if (proxyBusy || destroyed) return;
    proxyBusy = true;
    if (proxyStatus != null)
      proxyStatus.setText(ProxyManager.isEnabled(ctx) ? "正在建立加密连接…" : "正在关闭代理…");
    if (proxySwitch != null) {
      updatingSwitch = true;
      proxySwitch.setEnabled(false);
      updatingSwitch = false;
    }
    ProxyManager.prepare(
        ctx,
        new ProxyManager.Result() {
          public void ready(final boolean ok, final String message) {
            main.post(
                new Runnable() {
                  public void run() {
                    if (destroyed) return;
                    proxyBusy = false;
                    if (proxySwitch != null) proxySwitch.setEnabled(true);
                    boolean active = ProxyManager.isEnabled(ctx);
                    if (!ok) {
                      if (active) {
                        ProxyManager.setEnabled(ctx, false);
                        active = false;
                      }
                      loading.setVisibility(View.GONE);
                      status.setText("代理连接失败");
                      note(message);
                      Toast.makeText(ctx, "连接失败，已恢复直连", Toast.LENGTH_SHORT).show();
                    } else if (active) {
                      loading.setVisibility(View.GONE);
                      status.setText("经代理");
                      note(message);
                      showConnectedFlash(ProxyManager.currentName(ctx));
                      if (web != null) {
                        web.stopLoading();
                        if (web.getUrl() == null) loadUrl(HOME, "打开首页");
                        else web.reload();
                      }
                    } else {
                      status.setText("就绪");
                      note("已关闭代理，恢复直连");
                      Toast.makeText(ctx, "代理已关闭，已恢复直连", Toast.LENGTH_SHORT).show();
                      if (web != null) web.reload();
                    }
                    updateProxyButton();
                    if (proxyPanel != null && proxyPanel.getVisibility() == View.VISIBLE)
                      rebuildProxyPanel();
                  }
                });
          }
        });
  }

  private void commitKeypad() {
    if (keypad != null) keypad.setVisibility(View.GONE);
    navigate();
  }

  private TextView keycap(String text, boolean special) {
    TextView k = new TextView(ctx);
    k.setText(text);
    boolean action = text.equals("前往") || text.equals("完成");
    k.setTextSize(action || text.equals("空格") ? 14 : 17);
    k.setGravity(Gravity.CENTER);
    k.setClickable(true);
    k.setFocusable(false);
    k.setTextColor(action || (text.equals("⇧") && shift) ? 0xffffffff : INK);
    int fill = special ? 0xffabb1ba : 0xffffffff;
    if (action || (text.equals("⇧") && shift)) fill = BLUE;
    k.setBackgroundDrawable(round(fill, 0, 6));
    return k;
  }

  private void addKeyRow(String[] keys, String[] specials) {
    LinearLayout row = new LinearLayout(ctx);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER);
    row.setPadding(dp(3), 0, dp(3), dp(5));
    for (int i = 0; i < keys.length; i++) {
      final String label = keys[i];
      boolean sp = specials != null && specials[i].equals("1");
      TextView k = keycap(label, sp);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1);
      lp.setMargins(dp(3), 0, dp(3), 0);
      row.addView(k, lp);
      k.setOnClickListener(
          new View.OnClickListener() {
            public void onClick(View v) {
              keyStroke(label);
            }
          });
    }
    keyBody.addView(row);
  }

  private void rebuildKeyboard() {
    if (keyBody == null) return;
    keyBody.removeAllViews();
    if (!numMode) {
      addKeyRow(new String[] {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"}, null);
      addKeyRow(new String[] {"a", "s", "d", "f", "g", "h", "j", "k", "l"}, null);
      addKeyRow(
          new String[] {"⇧", "z", "x", "c", "v", "b", "n", "m", "⌫"},
          new String[] {"1", "0", "0", "0", "0", "0", "0", "0", "1"});
      if (webTyping)
        addKeyRow(
            new String[] {"123", "，", "。", "空格", "↵", "完成"},
            new String[] {"1", "0", "0", "0", "0", "1"});
      else
        addKeyRow(
            new String[] {"123", ".", "/", "-", "_", "前往"},
            new String[] {"1", "0", "0", "0", "0", "1"});
    } else {
      addKeyRow(new String[] {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"}, null);
      addKeyRow(new String[] {"-", "_", ".", "/", ":", "?", "=", "&", "%", "@"}, null);
      addKeyRow(new String[] {"+", ",", ";", "#", "(", ")", "[", "]", "'", "\""}, null);
      if (webTyping)
        addKeyRow(
            new String[] {"abc", "⌫", "空格", "↵", "完成"}, new String[] {"1", "1", "0", "0", "1"});
      else addKeyRow(new String[] {"abc", "⌫", "前往"}, new String[] {"1", "1", "1"});
    }
  }

  private void keyStroke(String label) {
    if (label.equals("⇧")) {
      shift = !shift;
      rebuildKeyboard();
      return;
    }
    if (label.equals("↵")) {
      if (webTyping) {
        if (compose.length() > 0) commitFirstCandidate();
        js("window.__miniEnter&&window.__miniEnter()");
      }
      return;
    }
    if (label.equals("完成")) {
      hideKeypad();
      return;
    }
    if (label.equals("123")) {
      numMode = true;
      shift = false;
      rebuildKeyboard();
      updateCandidates();
      return;
    }
    if (label.equals("abc")) {
      numMode = false;
      shift = false;
      rebuildKeyboard();
      updateCandidates();
      return;
    }
    if (label.equals("⌫")) {
      if (webTyping) {
        if (compose.length() > 0) {
          compose.deleteCharAt(compose.length() - 1);
          updateCandidates();
        } else js("window.__miniBack&&window.__miniBack()");
        return;
      }
      if (urlInput.length() > 0) {
        urlInput.deleteCharAt(urlInput.length() - 1);
        syncUrl();
      }
      return;
    }
    if (label.equals("空格")) {
      if (webTyping) {
        if (compose.length() > 0) {
          commitFirstCandidate();
        } else insertWeb(" ");
      } else {
        urlInput.append(" ");
        syncUrl();
      }
      return;
    }
    if (label.equals("前往")) {
      commitKeypad();
      return;
    }
    if (webTyping) {
      if (label.equals("，") || label.equals("。")) {
        if (compose.length() > 0) commitFirstCandidate();
        insertWeb(label);
        return;
      }
      boolean letter =
          label.length() == 1
              && ((label.charAt(0) >= 'a' && label.charAt(0) <= 'z')
                  || (label.charAt(0) >= 'A' && label.charAt(0) <= 'Z'));
      if (letter && !numMode && !shift && !literalTyping) {
        compose.append(label.toLowerCase(Locale.US));
        updateCandidates();
        return;
      }
      if (letter && !numMode) {
        if (compose.length() > 0) commitFirstCandidate();
        insertWeb(label);
        shift = false;
        rebuildKeyboard();
        return;
      }
      if (compose.length() > 0) commitFirstCandidate();
      insertWeb(label);
      return;
    }
    String ch = label;
    if (!numMode && shift && ch.length() == 1 && Character.isLetter(ch.charAt(0))) {
      ch = ch.toUpperCase(Locale.US);
      shift = false;
      rebuildKeyboard();
    }
    urlInput.append(ch);
    syncUrl();
  }

  private void insertWeb(String text) {
    if (!webTyping || text == null || text.length() == 0) return;
    js("window.__miniInsert&&window.__miniInsert(" + org.json.JSONObject.quote(text) + ")");
  }

  private void commitFirstCandidate() {
    String[] cs = AshPinyin.candidates(ctx, compose.toString());
    if (cs.length > 0) insertWeb(cs[0]);
    else insertWeb(compose.toString());
    compose.setLength(0);
    updateCandidates();
  }

  private void showToolbar() {
    if (candidateBar == null || candidateScroll == null) return;
    candidateBar.removeAllViews();
    candidateScroll.setVisibility(View.VISIBLE);
    if (webTyping) {
      addTool(
          "剪贴板",
          new Runnable() {
            public void run() {
              openClipboardPanel();
            }
          });
      addTool(
          "全选",
          new Runnable() {
            public void run() {
              selectAllWeb();
            }
          });
      addTool(
          "复制",
          new Runnable() {
            public void run() {
              copyWeb(false);
            }
          });
      addTool(
          "剪切",
          new Runnable() {
            public void run() {
              copyWeb(true);
            }
          });
      addTool(
          "粘贴",
          new Runnable() {
            public void run() {
              pasteWeb();
            }
          });
      addTool(
          selectMode ? "选择✓" : "选择",
          new Runnable() {
            public void run() {
              selectMode = !selectMode;
              updateCandidates();
              Toast.makeText(ctx, selectMode ? "选择模式：用 ← → 调整选区" : "已退出选择模式", Toast.LENGTH_SHORT)
                  .show();
            }
          });
      addTool(
          "←",
          new Runnable() {
            public void run() {
              moveWeb(-1);
            }
          });
      addTool(
          "→",
          new Runnable() {
            public void run() {
              moveWeb(1);
            }
          });
    } else {
      addTool(
          "剪贴板",
          new Runnable() {
            public void run() {
              openClipboardPanel();
            }
          });
      addTool(
          "粘贴",
          new Runnable() {
            public void run() {
              pasteWeb();
            }
          });
      addTool(
          "复制",
          new Runnable() {
            public void run() {
              copyUrl(false);
            }
          });
      addTool(
          "剪切",
          new Runnable() {
            public void run() {
              copyUrl(true);
            }
          });
      addTool(
          "清空",
          new Runnable() {
            public void run() {
              urlInput.setLength(0);
              syncUrl();
            }
          });
    }
  }

  private void addTool(String text, final Runnable action) {
    TextView t = label(text, 13, BLUE, false);
    t.setGravity(Gravity.CENTER);
    t.setPadding(dp(12), 0, dp(12), 0);
    t.setClickable(true);
    t.setFocusable(false);
    t.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            try {
              action.run();
            } catch (Exception ignored) {
            }
          }
        });
    candidateBar.addView(t, new LinearLayout.LayoutParams(-2, dp(42)));
  }

  private void updateCandidates() {
    if (candidateBar == null || candidateScroll == null) return;
    candidateBar.removeAllViews();
    if (!webTyping || compose.length() == 0 || literalTyping) {
      showToolbar();
      return;
    }
    candidateScroll.setVisibility(View.VISIBLE);
    String[] cs = AshPinyin.candidates(ctx, compose.toString());
    for (final String w : cs) {
      TextView t = label(w, 19, INK, false);
      t.setGravity(Gravity.CENTER);
      t.setPadding(dp(13), 0, dp(13), 0);
      t.setClickable(true);
      t.setFocusable(false);
      t.setOnClickListener(
          new View.OnClickListener() {
            public void onClick(View v) {
              insertWeb(w);
              compose.setLength(0);
              updateCandidates();
            }
          });
      candidateBar.addView(t, new LinearLayout.LayoutParams(-2, dp(42)));
    }
    final String letters = compose.toString();
    TextView raw =
        label(
            letters.length() > 15 ? letters.substring(letters.length() - 15) : letters,
            15,
            SECOND,
            false);
    raw.setGravity(Gravity.CENTER);
    raw.setPadding(dp(13), 0, dp(13), 0);
    raw.setClickable(true);
    raw.setFocusable(false);
    raw.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            insertWeb(letters);
            compose.setLength(0);
            updateCandidates();
          }
        });
    candidateBar.addView(raw, new LinearLayout.LayoutParams(-2, dp(42)));
  }

  private void copyWeb(final boolean cut) {
    if (!webTyping) {
      copyUrl(cut);
      return;
    }
    js(
        "(function(){var t='';try{t=window.__miniCopy?window.__miniCopy("
            + (cut ? "true" : "false")
            + "):'';}catch(e){}try{window.MiniKeyboard.clipboard(t||'',"
            + (cut ? "'cut'" : "'copy'")
            + ");}catch(e){}})()");
  }

  private void copyUrl(boolean cut) {
    String t = urlInput.toString();
    if (t.length() == 0) {
      Toast.makeText(ctx, "没有可复制的内容", Toast.LENGTH_SHORT).show();
      return;
    }
    writeSystemClip(t);
    if (cut) {
      urlInput.setLength(0);
      syncUrl();
      Toast.makeText(ctx, "已剪切", Toast.LENGTH_SHORT).show();
    } else Toast.makeText(ctx, "已复制", Toast.LENGTH_SHORT).show();
  }

  private void selectAllWeb() {
    if (!webTyping) return;
    js("window.__miniSelectAll&&window.__miniSelectAll()");
    selectMode = false;
    updateCandidates();
    Toast.makeText(ctx, "已全选，可点复制或剪切", Toast.LENGTH_SHORT).show();
  }

  private void moveWeb(int delta) {
    if (!webTyping) return;
    js(
        "window.__miniMove&&window.__miniMove("
            + delta
            + ","
            + (selectMode ? "true" : "false")
            + ")");
  }

  private void pasteWeb() {
    String t = readSystemClip();
    if (t == null || t.length() == 0) {
      Toast.makeText(ctx, "剪贴板是空的", Toast.LENGTH_SHORT).show();
      return;
    }
    if (webTyping) {
      if (compose.length() > 0) {
        compose.setLength(0);
        updateCandidates();
      }
      insertWeb(t);
    } else {
      urlInput.append(t.replaceAll("[\\r\\n\\s]+", ""));
      syncUrl();
    }
  }

  private void handleClipResult(String text, String action) {
    if (text == null || text.length() == 0) {
      Toast.makeText(ctx, "请先点“全选”，或用“选择”+←→选中文字", Toast.LENGTH_SHORT).show();
      return;
    }
    writeSystemClip(text);
    selectMode = false;
    updateCandidates();
    Toast.makeText(ctx, "cut".equals(action) ? "已剪切到剪贴板" : "已复制到剪贴板", Toast.LENGTH_SHORT).show();
  }

  private String readSystemClip() {
    try {
      if (clipboard == null) return "";
      ClipData cd = clipboard.getPrimaryClip();
      if (cd == null || cd.getItemCount() <= 0) return "";
      CharSequence cs = cd.getItemAt(0).coerceToText(ctx);
      return cs == null ? "" : cs.toString();
    } catch (Exception e) {
      return "";
    }
  }

  private void writeSystemClip(String text) {
    if (text == null || text.length() == 0) return;
    String t = text.length() > 20000 ? text.substring(0, 20000) : text;
    try {
      if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("文本", t));
    } catch (Exception ignored) {
    }
    rememberClip(t);
  }

  private void rememberClip(String text) {
    if (text == null || text.length() == 0) return;
    if (text.length() > 20000) text = text.substring(0, 20000);
    clipHistory.remove(text);
    clipHistory.add(0, text);
    while (clipHistory.size() > 20) clipHistory.remove(clipHistory.size() - 1);
    saveClipHistory();
  }

  private void syncSystemClipboard() {
    String t = readSystemClip();
    if (t != null && t.length() > 0 && (clipHistory.isEmpty() || !t.equals(clipHistory.get(0))))
      rememberClip(t);
  }

  private void loadClipHistory() {
    clipHistory.clear();
    try {
      String raw = ctx.getSharedPreferences("ash_clipboard", 0).getString("items", "[]");
      org.json.JSONArray a = new org.json.JSONArray(raw);
      for (int i = 0; i < a.length(); i++) {
        String s = a.optString(i, "");
        if (s.length() > 0) clipHistory.add(s);
      }
    } catch (Exception ignored) {
    }
  }

  private void saveClipHistory() {
    try {
      org.json.JSONArray a = new org.json.JSONArray();
      for (String s : clipHistory) a.put(s);
      ctx.getSharedPreferences("ash_clipboard", 0).edit().putString("items", a.toString()).apply();
    } catch (Exception ignored) {
    }
  }

  private void closeClipPanel() {
    if (clipPanel != null) {
      if (root != null && clipPanel.getParent() == root) root.removeView(clipPanel);

      clipPanel = null;
    }
  }

  private void openClipboardPanel() {
    if (root == null || destroyed) return;
    closeClipPanel();
    syncSystemClipboard();
    final FrameLayout parent = root;
    FrameLayout scrim = new FrameLayout(ctx);
    scrim.setBackgroundColor(0x66000000);
    scrim.setClickable(true);
    scrim.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            closeClipPanel();
          }
        });
    LinearLayout sheet = new LinearLayout(ctx);
    sheet.setOrientation(LinearLayout.VERTICAL);
    sheet.setBackgroundDrawable(round(0xffffffff, LINE, 18));
    sheet.setPadding(dp(16), dp(12), dp(16), dp(14));
    sheet.setClickable(true);
    sheet.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {}
        });
    LinearLayout head = new LinearLayout(ctx);
    head.setGravity(Gravity.CENTER_VERTICAL);
    head.addView(label("剪贴板", 18, INK, true), new LinearLayout.LayoutParams(0, dp(44), 1));
    TextView clear = navButton("清空", clipHistory.isEmpty() ? 0xffc7c7cc : BLUE, 13);
    head.addView(clear, new LinearLayout.LayoutParams(-2, dp(38)));
    clear.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            clipHistory.clear();
            saveClipHistory();
            closeClipPanel();
            openClipboardPanel();
          }
        });
    TextView close = navButton("关闭", BLUE, 14);
    head.addView(close, new LinearLayout.LayoutParams(-2, dp(38)));
    close.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            closeClipPanel();
          }
        });
    sheet.addView(head);
    sheet.addView(label("点一项即可粘贴到当前输入位置；复制的内容会自动保存在这里", 12, SECOND, false));
    ScrollView sc = new ScrollView(ctx);
    sc.setVerticalScrollBarEnabled(false);
    LinearLayout list = new LinearLayout(ctx);
    list.setOrientation(LinearLayout.VERTICAL);
    list.setPadding(0, dp(8), 0, 0);
    if (clipHistory.isEmpty()) {
      TextView empty = label("暂无剪贴板记录", 14, SECOND, false);
      empty.setGravity(Gravity.CENTER);
      empty.setPadding(0, dp(28), 0, dp(28));
      list.addView(empty, new LinearLayout.LayoutParams(-1, -2));
    } else {
      for (final String item : clipHistory) {
        String disp = item.replace("\r", " ").replace("\n", " ↵ ");
        if (disp.length() > 180) disp = disp.substring(0, 180) + "…";
        TextView row = label(disp, 15, INK, false);
        row.setPadding(dp(13), dp(10), dp(13), dp(10));
        row.setBackgroundDrawable(round(FIELD, 0, 10));
        row.setMaxLines(2);
        row.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.setClickable(true);
        row.setFocusable(false);
        row.setOnClickListener(
            new View.OnClickListener() {
              public void onClick(View v) {
                String t = item;
                closeClipPanel();
                writeSystemClip(t);
                if (webTyping) insertWeb(t);
                else {
                  urlInput.append(t.replaceAll("[\\r\\n\\s]+", ""));
                  syncUrl();
                }
                Toast.makeText(ctx, "已粘贴", Toast.LENGTH_SHORT).show();
              }
            });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(6);
        list.addView(row, lp);
      }
    }
    sc.addView(list, new ScrollView.LayoutParams(-1, -2));
    int histH = Math.min(280, Math.max(90, clipHistory.size() * 60 + 8));
    sheet.addView(sc, new LinearLayout.LayoutParams(-1, dp(histH)));
    FrameLayout.LayoutParams slp =
        new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    slp.leftMargin = dp(8);
    slp.rightMargin = dp(8);
    slp.bottomMargin = dp(8);
    scrim.addView(sheet, slp);
    parent.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
    clipPanel = scrim;
  }

  private void syncUrl() {
    urlBar.setText(urlInput.toString());
    urlBar.setSelection(urlInput.length());

  }

  private boolean prefBool(String key, boolean def) {
    try {
      return ctx.getSharedPreferences("ash_browser_ui", 0).getBoolean(key, def);
    } catch (Exception e) {
      return def;
    }
  }

  private void prefSetBool(String key, boolean v) {
    try {
      ctx.getSharedPreferences("ash_browser_ui", 0).edit().putBoolean(key, v).apply();
    } catch (Exception ignored) {
    }
  }

  private void prefSetString(String key, String v) {
    ctx.getSharedPreferences("ash_browser_ui", 0).edit().putString(key, v).apply();

  }

  private void maybeShowIntro() {
    if (destroyed || root == null) return;
    if (!prefBool("intro_enabled", true) || prefBool("intro_seen", false)) return;
    prefSetBool("intro_seen", true);
    BrowserIntro.show(ctx, root);

  }

  private void setNoImages(boolean on) {
    noImages = on;
    prefSetBool("no_image", on);
    try {
      if (web != null) {
        web.getSettings().setBlockNetworkImage(on);
        web.reload();
      }
    } catch (Exception ignored) {
    }
    Toast.makeText(ctx, on ? "无图模式已开启" : "无图模式已关闭", Toast.LENGTH_SHORT).show();
  }

  private void setDesktopSite(boolean on) {
    desktopSite = on;
    prefSetBool("desktop_site", on);
    try {
      if (web != null) {
        web.getSettings().setUserAgentString(on ? DESKTOP_UA : defaultUA);
        web.reload();
      }
    } catch (Exception ignored) {
    }
    Toast.makeText(ctx, on ? "已切换桌面版网站" : "已切换手机版网站", Toast.LENGTH_SHORT).show();
  }

  private void clearCacheNow() {
    if (web != null) web.clearCache(true);

    Toast.makeText(ctx, "缓存已清除", Toast.LENGTH_SHORT).show();
  }

  private void clearCookiesSafe() {
    long now = SystemClock.uptimeMillis();
    if (now - lastClearCookieAt > 3000) {
      lastClearCookieAt = now;
      Toast.makeText(ctx, "再点一次确认清除 Cookie（会退出网站登录）", Toast.LENGTH_LONG).show();
      return;
    }
    lastClearCookieAt = 0;
    try {
      CookieManager.getInstance().removeAllCookies(null);
      flushCookies();
    } catch (Exception ignored) {
    }
    Toast.makeText(ctx, "Cookie 已清除", Toast.LENGTH_SHORT).show();
  }

  private void clearSiteDataSafe() {
    long now = SystemClock.uptimeMillis();
    if (now - lastClearDataAt > 3000) {
      lastClearDataAt = now;
      Toast.makeText(ctx, "再点一次确认清除网站数据（缓存、Cookie、本地存储）", Toast.LENGTH_LONG).show();
      return;
    }
    lastClearDataAt = 0;
    try {
      CookieManager.getInstance().removeAllCookies(null);
      CookieManager.getInstance().flush();
    } catch (Exception ignored) {
    }
    WebStorage.getInstance().deleteAllData();

    try {
      if (web != null) {
        web.clearCache(true);
        web.clearHistory();
        web.reload();
      }
    } catch (Exception ignored) {
    }
    Toast.makeText(ctx, "网站数据已清除", Toast.LENGTH_SHORT).show();
  }

  private void closeSettingsPanel() {
    if (settingsPanel != null) {
      if (root != null && settingsPanel.getParent() == root) root.removeView(settingsPanel);

      settingsPanel = null;
    }
  }

  private TextView settingsSection(String text) {
    TextView t = label(text, 12, SECOND, true);
    t.setPadding(dp(4), dp(14), 0, dp(6));
    return t;
  }

  private LinearLayout settingsRow(String titleText, String subText, View right) {
    LinearLayout row = new LinearLayout(ctx);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setBackgroundDrawable(round(0xffffffff, LINE, 14));
    row.setPadding(dp(15), dp(11), dp(12), dp(11));
    LinearLayout tx = new LinearLayout(ctx);
    tx.setOrientation(LinearLayout.VERTICAL);
    TextView title = label(titleText, 16, INK, true);
    tx.addView(title);
    if (subText != null && subText.length() > 0) {
      TextView sub = label(subText, 11, SECOND, false);
      sub.setLineSpacing(0, 1.15f);
      sub.setPadding(0, dp(3), 0, 0);
      tx.addView(sub);
    }
    row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
    if (right != null) row.addView(right, new LinearLayout.LayoutParams(-2, -2));
    else {
      TextView ar = label("›", 22, 0xffc0c5ca, false);
      ar.setPadding(dp(8), 0, dp(2), 0);
      row.addView(ar);
    }
    return row;
  }

  private android.graphics.drawable.Drawable loadAuthorAvatar() {
    try (InputStream in = ctx.getAssets().open("author_avatar.jpg")) {
      return android.graphics.drawable.Drawable.createFromStream(in, "author_avatar");
    } catch (Exception e) {
      return null;
    }
  }

  private void openSettingsPanel() {
    if (root == null || destroyed) return;
    closeClipPanel();
    closeSettingsPanel();
    if (proxyPanel != null) proxyPanel.setVisibility(View.GONE);
    LinearLayout page = new LinearLayout(ctx);
    page.setOrientation(LinearLayout.VERTICAL);
    page.setBackgroundColor(0xfff2f2f7);
    page.setClickable(true);
    page.setPadding(dp(18), dp(16), dp(18), dp(10));
    LinearLayout head = new LinearLayout(ctx);
    head.setGravity(Gravity.CENTER_VERTICAL);
    head.addView(label("设置", 24, INK, true), new LinearLayout.LayoutParams(0, dp(48), 1));
    TextView close = navButton("关闭", BLUE, 16);
    head.addView(close, new LinearLayout.LayoutParams(-2, dp(44)));
    close.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            closeSettingsPanel();
          }
        });
    page.addView(head);
    ScrollView sc = new ScrollView(ctx);
    sc.setVerticalScrollBarEnabled(false);
    LinearLayout body = new LinearLayout(ctx);
    body.setOrientation(LinearLayout.VERTICAL);
    body.setPadding(0, 0, 0, dp(12));
    body.addView(settingsSection("启动"));
    final Switch introSw = new Switch(ctx);
    introSw.setShowText(false);
    introSw.setChecked(prefBool("intro_enabled", true));
    final LinearLayout introRow = settingsRow("首次启动动画", "仅第一次进入浏览器时显示“一切准备就绪”激活页", introSw);
    introSw.setOnCheckedChangeListener(
        new CompoundButton.OnCheckedChangeListener() {
          public void onCheckedChanged(CompoundButton b, boolean c) {
            prefSetBool("intro_enabled", c);
          }
        });
    introRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            introSw.toggle();
          }
        });
    body.addView(introRow, new LinearLayout.LayoutParams(-1, -2));
    TextView resetBtn = label("重置", 14, BLUE, true);
    resetBtn.setPadding(dp(8), dp(6), dp(4), dp(6));
    LinearLayout resetRow = settingsRow("重置启动动画", "下次进入浏览器重新播放一次启动动画", resetBtn);
    resetRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            prefSetBool("intro_enabled", true);
            prefSetBool("intro_seen", false);
            introSw.setChecked(true);
            Toast.makeText(ctx, "已重置，下次进入浏览器会播放启动动画", Toast.LENGTH_SHORT).show();
          }
        });
    body.addView(resetRow, new LinearLayout.LayoutParams(-1, -2));
    body.addView(settingsSection("进入浏览器"));
    BangTap.refreshTrigger(ctx);
    final Switch letterSw = new Switch(ctx);
    letterSw.setShowText(false);
    letterSw.setChecked(BangTap.isLetterTriggerEnabled(ctx));
    final LinearLayout letterRow = settingsRow("26键字母口令进入", "在搜狗26键键盘依次输入口令字母，也能直接打开浏览器", letterSw);
    letterSw.setOnCheckedChangeListener(
        new CompoundButton.OnCheckedChangeListener() {
          public void onCheckedChanged(CompoundButton b, boolean c) {
            prefSetBool("letters_enabled", c);
            BangTap.refreshTrigger(ctx);
          }
        });
    letterRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            letterSw.toggle();
          }
        });
    body.addView(letterRow, new LinearLayout.LayoutParams(-1, -2));
    final EditText codeEdit = new EditText(ctx);
    codeEdit.setSingleLine(true);
    codeEdit.setTextSize(15);
    codeEdit.setTextColor(INK);
    codeEdit.setGravity(Gravity.CENTER);
    codeEdit.setPadding(dp(8), 0, dp(8), 0);
    codeEdit.setBackgroundDrawable(round(FIELD, 0, 10));
    codeEdit.setWidth(dp(118));
    codeEdit.setInputType(
        InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    codeEdit.setImeOptions(EditorInfo.IME_ACTION_DONE);
    codeEdit.setFilters(
        new InputFilter[] {
          new InputFilter.LengthFilter(12),
          new InputFilter() {
            public CharSequence filter(
                CharSequence source, int start, int end, Spanned dest, int dstart, int dend) {
              StringBuilder b = new StringBuilder();
              for (int i = start; i < end; i++) {
                char ch = Character.toLowerCase(source.charAt(i));
                if (ch >= 'a' && ch <= 'z') b.append(ch);
              }
              return b.length() == end - start ? null : b;
            }
          }
        });
    codeEdit.setText(BangTap.getLetterCode(ctx));
    codeEdit.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void onTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable s) {
            prefSetString("letters_code", s.toString());
            BangTap.refreshTrigger(ctx);
          }
        });
    final LinearLayout codeRow = settingsRow("字母口令", "3–12位小写字母，默认 ashdakai，改完立即生效", codeEdit);
    codeRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            codeEdit.requestFocus();
          }
        });
    body.addView(codeRow, new LinearLayout.LayoutParams(-1, -2));
    body.addView(settingsSection("页面"));
    final Switch imgSw = new Switch(ctx);
    imgSw.setShowText(false);
    imgSw.setChecked(noImages);
    final LinearLayout imgRow = settingsRow("无图模式", "不加载网页图片，省流量", imgSw);
    imgSw.setOnCheckedChangeListener(
        new CompoundButton.OnCheckedChangeListener() {
          public void onCheckedChanged(CompoundButton b, boolean c) {
            setNoImages(c);
          }
        });
    imgRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            imgSw.toggle();
          }
        });
    body.addView(imgRow, new LinearLayout.LayoutParams(-1, -2));
    final Switch deskSw = new Switch(ctx);
    deskSw.setShowText(false);
    deskSw.setChecked(desktopSite);
    final LinearLayout deskRow = settingsRow("桌面版网站", "以电脑版页面显示，适合平板", deskSw);
    deskSw.setOnCheckedChangeListener(
        new CompoundButton.OnCheckedChangeListener() {
          public void onCheckedChanged(CompoundButton b, boolean c) {
            setDesktopSite(c);
          }
        });
    deskRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            deskSw.toggle();
          }
        });
    body.addView(deskRow, new LinearLayout.LayoutParams(-1, -2));
    final Switch logSw = new Switch(ctx);
    logSw.setShowText(false);
    logSw.setChecked(logPanelVisible);
    final LinearLayout logRow = settingsRow("页面日志悬浮窗", "显示或隐藏浏览器里的页面日志", logSw);
    logSw.setOnCheckedChangeListener(
        new CompoundButton.OnCheckedChangeListener() {
          public void onCheckedChanged(CompoundButton b, boolean c) {
            setLogVisible(c);
          }
        });
    logRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            logSw.toggle();
          }
        });
    body.addView(logRow, new LinearLayout.LayoutParams(-1, -2));
    body.addView(settingsSection("网络与工具"));
    boolean proxyOn = ProxyManager.isEnabled(ctx);
    LinearLayout proxyRow =
        settingsRow(
            "浏览器代理", proxyOn ? "已开启 · " + ProxyManager.currentName(ctx) : "未开启 · 点击进入代理设置", null);
    proxyRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            closeSettingsPanel();
            if (proxyPanel != null) proxyPanel.setVisibility(View.GONE);
            toggleProxyPanel();
          }
        });
    body.addView(proxyRow, new LinearLayout.LayoutParams(-1, -2));
    body.addView(settingsSection("数据"));
    LinearLayout cacheRow = settingsRow("清除缓存", "清理网页缓存文件", label("清除", 14, BLUE, true));
    cacheRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            clearCacheNow();
          }
        });
    body.addView(cacheRow, new LinearLayout.LayoutParams(-1, -2));
    LinearLayout cookieRow =
        settingsRow("清除 Cookie", "会退出所有网站的登录状态，需连点两次确认", label("清除", 14, RED, true));
    cookieRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            clearCookiesSafe();
          }
        });
    body.addView(cookieRow, new LinearLayout.LayoutParams(-1, -2));
    LinearLayout dataRow =
        settingsRow("清除网站数据", "Cookie、缓存、本地存储全部清理，需连点两次确认", label("清除", 14, RED, true));
    dataRow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            clearSiteDataSafe();
          }
        });
    body.addView(dataRow, new LinearLayout.LayoutParams(-1, -2));
    body.addView(settingsSection("关于作者"));
    LinearLayout about = new LinearLayout(ctx);
    about.setOrientation(LinearLayout.HORIZONTAL);
    about.setGravity(Gravity.CENTER_VERTICAL);
    about.setBackgroundDrawable(round(0xffffffff, LINE, 16));
    about.setPadding(dp(16), dp(16), dp(16), dp(16));
    FrameLayout avBox = new FrameLayout(ctx);
    android.graphics.drawable.Drawable av = loadAuthorAvatar();
    if (av != null) {
      ImageView iv = new ImageView(ctx);
      iv.setImageDrawable(av);
      iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
      GradientDrawable ring = new GradientDrawable();
      ring.setShape(GradientDrawable.OVAL);
      ring.setColor(0xffeef2f5);
      iv.setBackgroundDrawable(ring);
      if (Build.VERSION.SDK_INT >= 21) iv.setClipToOutline(true);
      avBox.addView(iv, new FrameLayout.LayoutParams(dp(62), dp(62)));
    } else {
      TextView fb = label("诉", 28, 0xffffffff, true);
      fb.setGravity(Gravity.CENTER);
      GradientDrawable abg =
          new GradientDrawable(
              GradientDrawable.Orientation.TL_BR, new int[] {0xff0a84ff, 0xff30d158});
      abg.setShape(GradientDrawable.OVAL);
      fb.setBackgroundDrawable(abg);
      avBox.addView(fb, new FrameLayout.LayoutParams(dp(62), dp(62)));
    }
    about.addView(avBox, new LinearLayout.LayoutParams(dp(62), dp(62)));
    LinearLayout info = new LinearLayout(ctx);
    info.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1);
    ilp.leftMargin = dp(14);
    about.addView(info, ilp);
    info.addView(label("作者", 11, SECOND, true));
    info.addView(label("诉词", 25, INK, true));
    TextView motto = label("开源仓库：github.com/xifaqwe", 12, BLUE, false);
    motto.setPadding(0, dp(4), 0, dp(4));
    info.addView(motto);
    info.addView(label("ASH 定制浏览器 · 版本 10.19.104.2409091738", 11, SECOND, false));
    body.addView(about, new LinearLayout.LayoutParams(-1, -2));
    sc.addView(body, new ScrollView.LayoutParams(-1, -2));
    page.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
    root.addView(page, new FrameLayout.LayoutParams(-1, -1));
    settingsPanel = page;
  }

  private void showConnectedFlash(String nodeName) {
    final FrameLayout parent = root;
    if (destroyed || parent == null) return;
    if (connectionFlash != null) {
      parent.removeView(connectionFlash);

      connectionFlash = null;
    }
    final int token = ++flashToken;
    FrameLayout overlay = new FrameLayout(ctx);
    overlay.setClickable(false);
    overlay.setFocusable(false);
    LinearLayout card = new LinearLayout(ctx);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setGravity(Gravity.CENTER_HORIZONTAL);
    card.setPadding(dp(28), dp(22), dp(28), dp(20));
    GradientDrawable bg =
        new GradientDrawable(
            GradientDrawable.Orientation.TL_BR, new int[] {0xf2132028, 0xf2081016});
    bg.setCornerRadius(dp(24));
    bg.setStroke(dp(1), 0xff42e6a4);
    card.setBackgroundDrawable(bg);
    if (Build.VERSION.SDK_INT >= 21) card.setElevation(dp(18));
    TextView icon = new TextView(ctx);
    icon.setText("✓");
    icon.setTextSize(26);
    icon.setTextColor(0xffffffff);
    icon.setGravity(Gravity.CENTER);
    icon.setTypeface(Typeface.DEFAULT_BOLD);
    GradientDrawable circle = new GradientDrawable();
    circle.setShape(GradientDrawable.OVAL);
    circle.setColor(0xff22c55e);
    icon.setBackgroundDrawable(circle);
    card.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
    TextView top = label("CONNECTED", 11, 0xff5eead4, true);
    top.setLetterSpacing(0.2f);

    top.setPadding(0, dp(13), 0, 0);
    card.addView(top);
    TextView title = label("已连接国际互联网", 22, 0xffffffff, true);
    title.setPadding(0, dp(4), 0, 0);
    card.addView(title);
    String nm = nodeName == null ? "" : nodeName.trim();
    if (nm.length() > 24) nm = nm.substring(0, 24) + "…";
    TextView sub = label("加密通道已建立  ·  " + nm, 12, 0xccffffff, false);
    sub.setPadding(0, dp(6), 0, 0);
    card.addView(sub);
    FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
    cp.leftMargin = dp(26);
    cp.rightMargin = dp(26);
    overlay.addView(card, cp);
    overlay.setAlpha(0f);
    card.setScaleX(0.82f);
    card.setScaleY(0.82f);
    card.setTranslationY(dp(16));
    parent.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    connectionFlash = overlay;
    card.animate()
        .scaleX(1f)
        .scaleY(1f)
        .translationY(0)
        .setDuration(260)
        .setInterpolator(new android.view.animation.DecelerateInterpolator())
        .start();
    overlay.animate().alpha(1f).setDuration(220).start();
    icon.animate()
        .scaleX(1.14f)
        .scaleY(1.14f)
        .setStartDelay(250)
        .setDuration(170)
        .withEndAction(
            new Runnable() {
              public void run() {
                if (!destroyed && connectionFlash == overlay)
                  icon.animate().scaleX(1f).scaleY(1f).setDuration(190).start();
              }
            })
        .start();
    main.postDelayed(
        new Runnable() {
          public void run() {
            if (destroyed || connectionFlash != overlay || token != flashToken || parent == null)
              return;
            overlay
                .animate()
                .alpha(0f)
                .setDuration(400)
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(
                    new Runnable() {
                      public void run() {
                        parent.removeView(overlay);

                        if (connectionFlash == overlay) connectionFlash = null;
                      }
                    })
                .start();
          }
        },
        2600);
  }

  private void toggleProxyPanel() {
    if (proxyPanel == null) {
      proxyPanel = new LinearLayout(ctx);
      proxyPanel.setOrientation(LinearLayout.VERTICAL);
      proxyPanel.setBackgroundColor(0xfff2f2f7);
      proxyPanel.setClickable(true);
      proxyPanel.setPadding(dp(20), dp(18), dp(20), dp(14));
      LinearLayout head = new LinearLayout(ctx);
      head.setGravity(Gravity.CENTER_VERTICAL);
      TextView title = label("浏览器代理", 22, INK, true);
      head.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
      TextView close = navButton("关闭", BLUE, 16);
      head.addView(close, new LinearLayout.LayoutParams(-2, dp(44)));
      close.setOnClickListener(
          new View.OnClickListener() {
            public void onClick(View v) {
              proxyPanel.setVisibility(View.GONE);
            }
          });
      proxyPanel.addView(head);
      LinearLayout swRow = new LinearLayout(ctx);
      swRow.setOrientation(LinearLayout.HORIZONTAL);
      swRow.setGravity(Gravity.CENTER_VERTICAL);
      swRow.setBackgroundDrawable(round(0xffffffff, LINE, 14));
      swRow.setPadding(dp(16), dp(10), dp(10), dp(10));
      LinearLayout swText = new LinearLayout(ctx);
      swText.setOrientation(LinearLayout.VERTICAL);
      swText.addView(label("启用代理", 17, INK, true));
      swText.addView(label("一键连接所选节点", 12, SECOND, false));
      swRow.addView(swText, new LinearLayout.LayoutParams(0, -2, 1));
      proxySwitch = new Switch(ctx);
      proxySwitch.setShowText(false);
      swRow.addView(proxySwitch, new LinearLayout.LayoutParams(-2, -2));
      proxySwitch.setOnCheckedChangeListener(
          new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
              if (updatingSwitch) return;
              if (proxyBusy) {
                updatingSwitch = true;
                b.setChecked(ProxyManager.isEnabled(ctx));
                updatingSwitch = false;
                return;
              }
              if (checked) ProxyManager.ensureDefaultNode(ctx);
              ProxyManager.setEnabled(ctx, checked);
              applySelectedNode();
            }
          });
      proxyPanel.addView(swRow, new LinearLayout.LayoutParams(-1, -2));
      proxyStatus = label("", 14, INK, false);
      proxyStatus.setPadding(dp(2), dp(12), 0, dp(8));
      proxyPanel.addView(proxyStatus);
      TextView info = label("仅此浏览器的网页走所选节点，不接管平板其他 App。", 12, SECOND, false);
      info.setLineSpacing(0, 1.25f);
      info.setPadding(dp(2), 0, 0, dp(10));
      proxyPanel.addView(info);
      ScrollView sc = new ScrollView(ctx);
      sc.setBackgroundDrawable(round(0xffffffff, LINE, 14));
      proxyList = new LinearLayout(ctx);
      proxyList.setOrientation(LinearLayout.VERTICAL);
      proxyList.setPadding(dp(6), dp(5), dp(6), dp(5));
      sc.addView(proxyList, new ScrollView.LayoutParams(-1, -2));
      proxyPanel.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
      root.addView(proxyPanel, new FrameLayout.LayoutParams(-1, -1));
    }
    if (proxyPanel.getVisibility() == View.VISIBLE) {
      proxyPanel.setVisibility(View.GONE);
      return;
    }
    rebuildProxyPanel();
    proxyPanel.setVisibility(View.VISIBLE);
  }

  private void rebuildProxyPanel() {
    if (proxyList == null) return;
    proxyList.removeAllViews();
    String cur = ProxyManager.currentId(ctx);
    boolean on = ProxyManager.isEnabled(ctx);
    if (proxySwitch != null) {
      updatingSwitch = true;
      proxySwitch.setChecked(on);
      proxySwitch.setEnabled(!proxyBusy);
      updatingSwitch = false;
    }
    if (proxyStatus != null)
      proxyStatus.setText(
          proxyBusy
              ? "正在建立连接…"
              : (on ? "已开启  ·  " + ProxyManager.currentName(ctx) : "未开启  ·  选择节点后打开开关"));
    org.json.JSONArray arr = ProxyManager.nodes(ctx);
    for (int i = 0; i < arr.length(); i++) {
      org.json.JSONObject n = arr.optJSONObject(i);
      if (n == null) continue;
      String id = n.optString("id");
      String kind = "hysteria2".equals(n.optString("type")) ? "Hysteria2" : "VLESS";
      if (n.optJSONObject("tls") != null && n.optJSONObject("tls").optJSONObject("reality") != null)
        kind += " Reality";
      addProxyRow(n.optString("name", id), kind, id.equals(cur), id);
    }
    updateProxyButton();
  }

  private void addProxyRow(final String title, String subtitle, boolean active, final String id) {
    LinearLayout row = new LinearLayout(ctx);
    row.setOrientation(LinearLayout.VERTICAL);
    row.setPadding(dp(12), dp(9), dp(12), dp(9));
    row.setClickable(true);
    row.setFocusable(false);
    row.setBackgroundDrawable(round(active ? 0xffe7f1ff : 0xffffffff, 0, 9));
    row.addView(label((active ? "● " : "○ ") + title, 15, active ? BLUE : INK, active));
    if (subtitle.length() > 0) row.addView(label(subtitle, 11, SECOND, false));
    row.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            if (proxyBusy) return;
            ProxyManager.select(ctx, id);
            rebuildProxyPanel();
            if (ProxyManager.isEnabled(ctx)) applySelectedNode();
          }
        });
    proxyList.addView(row, new LinearLayout.LayoutParams(-1, -2));
  }

  boolean back() {
    try {
      if (web != null && web.canGoBack()) {
        web.goBack();
        updateNav();
        return true;
      }
    } catch (Exception ignored) {
    }
    return false;
  }

  private void navigate() {
    if (web == null || destroyed) return;
    String target = normalizeUrl(urlBar.getText().toString());
    if (target == null) {
      status.setText("网址格式不支持");
      note("网址格式不支持");
      return;
    }
    hideKeypad();
    urlBar.clearFocus();
    hideIme();
    loadUrl(target, "打开网址");
  }

  private void loadUrl(String target, String label) {
    if (destroyed || web == null) return;
    if (++loads > 120) {
      status.setText("达到加载上限");
      note("已达到本窗口加载上限，请关闭后重开");
      return;
    }
    status.setText("正在加载");
    link.setText(host(target));
    note(label + "  " + host(target) + "  第 " + loads + " 次");
    web.loadUrl(target);
    updateNav();
  }

  void onNewIntent() {
    if (web == null) return;
    hideKeypad();
    urlBar.setText(HOME);
    urlBar.clearFocus();
    note("通过快捷键重新进入");
    loadUrl(HOME, "打开首页");
  }

  void resume() {
    if (destroyed) return;
    if (web != null) web.onResume();
  }

  void pause() {
    if (web != null)
      web.onPause();

    flushCookies();
  }

  void destroy() {
    if (destroyed) return;
    destroyed = true;
    events.clear();
    main.removeCallbacksAndMessages(null);
    flushCookies();
    closeClipPanel();
    closeSettingsPanel();
    if (web != null) {
      try {
        web.stopLoading();
        web.removeJavascriptInterface("MiniKeyboard");
        web.setWebChromeClient(null);
        web.setWebViewClient(null);
        web.destroy();
      } catch (Exception ignored) {
      }
      web = null;
    }
    log = null;
    loading = null;
    urlBar = null;
    root = null;
    logScroll = null;
    keypad = null;
    keyBody = null;
    candidateBar = null;
    candidateScroll = null;
    proxyPanel = null;
    proxyList = null;
    ProxyManager.release(ctx);

  }
}
