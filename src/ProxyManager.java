package com.sohu.inputmethod.sogou;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Owns the per-app WebView proxy. Other applications' traffic is not routed by this class. */
final class ProxyManager {
  private static final String PREFS = "ash_browser_proxy", KEY = "selected_node";
  private static final Handler main = new Handler(Looper.getMainLooper());
  private static final ExecutorService worker = Executors.newSingleThreadExecutor();
  private static Process proc;
  private static String runningId;
  private static int port;
  private static int activeUi;
  private static final Object lock = new Object();

  interface Result {
    void ready(boolean ok, String message);
  }

  private ProxyManager() {}

  static synchronized void acquire() {
    activeUi++;
  }

  static synchronized void release(Context context) {
    activeUi--;
    if (activeUi > 0) return;
    activeUi = 0;
    final Context app = context.getApplicationContext();
    worker.execute(
        new Runnable() {
          public void run() {
            stopEngine();
            clearOverride(
                new Runnable() {
                  public void run() {}
                });
          }
        });
  }

  static JSONArray nodes(Context c) {
    try (InputStream in = c.getAssets().open("nodes.json")) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] b = new byte[4096];
      int n;
      while ((n = in.read(b)) > 0) out.write(b, 0, n);
      return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8))
          .getJSONArray("nodes");
    } catch (Exception e) {
      return new JSONArray();
    }
  }

  private static String selected(Context c) {
    return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "");
  }

  private static void save(Context c, String id) {
    c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY, id == null ? "" : id)
        .commit();
  }

  static void select(Context c, String id) {
    save(c.getApplicationContext(), id);
  }

  static String currentId(Context c) {
    return selected(c.getApplicationContext());
  }

  static boolean isEnabled(Context c) {
    SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    if (p.contains("enabled")) return p.getBoolean("enabled", false);
    return p.getString(KEY, "").length() > 0;
  }

  static void setEnabled(Context c, boolean on) {
    c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("enabled", on).apply();
  }

  static String ensureDefaultNode(Context c) {
    String id = selected(c);
    if (id.length() > 0) return id;
    JSONArray a = nodes(c);
    if (a.length() > 0) {
      JSONObject n = a.optJSONObject(0);
      if (n != null) {
        id = n.optString("id");
        save(c, id);
      }
    }
    return id;
  }

  static String currentName(Context c) {
    String id = selected(c);
    if (id.length() == 0) return "直连";
    JSONArray a = nodes(c);
    for (int i = 0; i < a.length(); i++) {
      JSONObject n = a.optJSONObject(i);
      if (n != null && id.equals(n.optString("id"))) return n.optString("name", id);
    }
    return "直连";
  }

  private static JSONObject findNode(Context c, String id) {
    JSONArray a = nodes(c);
    for (int i = 0; i < a.length(); i++) {
      JSONObject n = a.optJSONObject(i);
      if (n != null && id.equals(n.optString("id"))) return n;
    }
    return null;
  }

  /** Save selection and apply it. Callback is on the main thread. */
  static void choose(final Context context, final String id, final Result result) {
    final Context app = context.getApplicationContext();
    save(app, id);
    prepare(app, result);
  }

  /** Ensures the selected route is active and installs/clears the WebView-only proxy override. */
  static void prepare(final Context context, final Result result) {
    final Context app = context.getApplicationContext();
    worker.execute(
        new Runnable() {
          public void run() {
            boolean on = isEnabled(app);
            String id = selected(app);
            if (!on) {
              stopEngine();
              clearOverride(
                  new Runnable() {
                    public void run() {
                      fire(result, true, "直连（未使用代理）");
                    }
                  });
              return;
            }
            if (id.length() == 0) id = ensureDefaultNode(app);
            if (id.length() == 0) {
              stopEngine();
              clearOverride(
                  new Runnable() {
                    public void run() {
                      fire(result, false, "没有可用节点");
                    }
                  });
              return;
            }
            if (Build.VERSION.SDK_INT < 21
                || !WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
              stopEngine();
              clearOverride(
                  new Runnable() {
                    public void run() {
                      fire(result, false, "此系统 WebView 不支持浏览器代理，请更新 Android System WebView");
                    }
                  });
              return;
            }
            JSONObject node = findNode(app, id);
            if (node == null) {
              stopEngine();
              clearOverride(
                  new Runnable() {
                    public void run() {
                      fire(result, false, "找不到所选节点，请重新选择");
                    }
                  });
              return;
            }
            String msg = "";
            synchronized (lock) {
              if (proc != null && id.equals(runningId) && isAlive(proc) && canConnect(port)) {
                msg = currentName(app);
              } else {
                stopEngine();
                try {
                  port = startEngine(app, node);
                  runningId = id;
                  msg = currentName(app);
                } catch (Exception e) {
                  stopEngine();
                }
              }
            }
            if (port <= 0) {
              clearOverride(
                  new Runnable() {
                    public void run() {
                      fire(result, false, "节点启动失败，请查看浏览器代理状态或切换直连");
                    }
                  });
              return;
            }
            final int p = port;
            try {
              ProxyConfig cfg =
                  new ProxyConfig.Builder()
                      .addProxyRule("http://127.0.0.1:" + p)
                      .bypassSimpleHostnames()
                      .addBypassRule("127.0.0.1")
                      .addBypassRule("localhost")
                      .build();
              ProxyController.getInstance()
                  .setProxyOverride(
                      cfg,
                      new Executor() {
                        public void execute(Runnable r) {
                          main.post(r);
                        }
                      },
                      new Runnable() {
                        public void run() {
                          fire(result, true, "已连接节点：" + currentName(app));
                        }
                      });
            } catch (Exception e) {
              clearOverride(
                  new Runnable() {
                    public void run() {
                      fire(result, false, "浏览器代理设置失败");
                    }
                  });
            }
          }
        });
  }

  private static void fire(Result r, boolean ok, String m) {
    if (r != null) r.ready(ok, m);
  }

  private static void stopEngine() {
    synchronized (lock) {
      Process p = proc;
      proc = null;
      runningId = null;
      port = 0;
      if (p != null) {
        try {
          p.destroy();
        } catch (Exception ignored) {
        }
        try {
          if (!p.waitFor(700, TimeUnit.MILLISECONDS)) p.destroyForcibly();
        } catch (Exception ignored) {
        }
      }
    }
  }

  private static boolean isAlive(Process p) {
    try {
      return p.isAlive();
    } catch (Exception e) {
      return false;
    }
  }

  private static boolean canConnect(int p) {
    if (p <= 0) return false;
    Socket s = new Socket();
    try {
      s.connect(new InetSocketAddress("127.0.0.1", p), 250);
      return true;
    } catch (Exception e) {
      return false;
    } finally {
      try {
        s.close();
      } catch (Exception ignored) {
      }
    }
  }

  private static int freePort() throws IOException {
    ServerSocket s = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
    try {
      return s.getLocalPort();
    } finally {
      try {
        s.close();
      } catch (Exception ignored) {
      }
    }
  }

  private static void clearOverride(final Runnable after) {
    try {
      if (Build.VERSION.SDK_INT < 21
          || !WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
        main.post(after);
        return;
      }
      ProxyController.getInstance()
          .clearProxyOverride(
              new Executor() {
                public void execute(Runnable r) {
                  main.post(r);
                }
              },
              new Runnable() {
                public void run() {
                  main.post(after);
                }
              });
    } catch (Exception e) {
      main.post(after);
    }
  }

  private static File findEngine(Context c) {
    ArrayList<File> paths = new ArrayList<File>();
    try {
      String d = c.getApplicationInfo().nativeLibraryDir;
      if (d != null) paths.add(new File(d, "libashproxy.so"));
    } catch (Exception ignored) {
    }
    paths.add(new File("/system/app/HatSogouInput/lib/arm/libashproxy.so"));
    paths.add(new File("/system/lib/libashproxy.so"));
    for (File f : paths) {
      try {
        if (f.isFile() && f.canExecute()) return f;
      } catch (Exception ignored) {
      }
    }
    return null;
  }

  private static int startEngine(Context c, JSONObject node) throws Exception {
    File bin = findEngine(c);
    if (bin == null) throw new IOException("缺少代理组件");
    File dir = new File(c.getFilesDir(), "proxy");
    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("无法建立代理目录");
    File[] oldFiles = dir.listFiles();
    if (oldFiles != null)
      for (File f : oldFiles) {
        String n = f.getName();
        if (n.startsWith("run-") || n.equals("engine.log")) {
          try {
            f.delete();
          } catch (Exception ignored) {
          }
        }
      }
    int p = freePort();
    JSONObject out = new JSONObject();
    Iterator<String> it = node.keys();
    while (it.hasNext()) {
      String k = it.next();
      if (!"id".equals(k) && !"name".equals(k)) out.put(k, node.get(k));
    }
    out.put("tag", "proxy");
    JSONObject root = new JSONObject();
    JSONObject log = new JSONObject();
    log.put("level", "warn");
    root.put("log", log);
    JSONArray in = new JSONArray();
    JSONObject inbound = new JSONObject();
    inbound.put("type", "mixed");
    inbound.put("tag", "local");
    inbound.put("listen", "127.0.0.1");
    inbound.put("listen_port", p);
    in.put(inbound);
    root.put("inbounds", in);
    JSONArray outs = new JSONArray();
    outs.put(out);
    JSONObject direct = new JSONObject();
    direct.put("type", "direct");
    direct.put("tag", "direct");
    outs.put(direct);
    root.put("outbounds", outs);
    JSONObject dns = new JSONObject();
    JSONArray ss = new JSONArray();
    JSONObject server = new JSONObject();
    server.put("type", "udp");
    server.put("tag", "resolver");
    server.put("server", "223.5.5.5");
    ss.put(server);
    dns.put("servers", ss);
    dns.put("final", "resolver");
    root.put("dns", dns);
    JSONObject route = new JSONObject();
    route.put("final", "proxy");
    route.put("default_domain_resolver", "resolver");
    root.put("route", route);
    File cfg = new File(dir, "run-" + p + ".json");
    try (FileOutputStream f = new FileOutputStream(cfg)) {
      f.write(root.toString().getBytes(StandardCharsets.UTF_8));
      f.getFD().sync();
    }
    File logFile = new File(dir, "engine.log");
    ProcessBuilder pb =
        new ProcessBuilder(bin.getAbsolutePath(), "run", "-c", cfg.getAbsolutePath());
    pb.environment().put("HOME", dir.getAbsolutePath());
    pb.environment().put("TMPDIR", dir.getAbsolutePath());
    pb.directory(dir);
    pb.redirectErrorStream(true);
    pb.redirectOutput(ProcessBuilder.Redirect.appendTo(logFile));
    Process started;
    try {
      started = pb.start();
    } catch (Exception e) {
      cfg.delete();
      throw new IOException("代理进程无法启动");
    }
    synchronized (lock) {
      proc = started;
    }
    for (int i = 0; i < 60; i++) {
      if (!isAlive(started)) {
        cfg.delete();
        try {
          started.waitFor();
        } catch (Exception ignored) {
        }
        throw new IOException("代理进程退出");
      }
      if (canConnect(p)) {
        cfg.delete();
        return p;
      }
      Thread.sleep(150);
    }
    cfg.delete();
    throw new IOException("代理端口未就绪");
  }
}
