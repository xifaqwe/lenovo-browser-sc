package com.sohu.inputmethod.sogou;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Offline full-pinyin lookup for the in-browser keyboard. Never logs or transmits keystrokes. */
final class AshPinyin {
  private static TreeMap<String, String[]> table;
  private static Map<String, Integer> scores;
  private static double totalWords = 60000000d;

  private AshPinyin() {}

  static String[] candidates(Context ctx, String key) {
    if (key == null || key.length() == 0) return new String[0];
    Map<String, String[]> m = load(ctx);
    LinkedHashSet<String> out = new LinkedHashSet<String>();
    String composed = compose(key);
    if (composed != null) out.add(composed);
    String[] exact = m.get(key);
    if (exact != null) {
      for (String w : exact) {
        out.add(w);
        if (out.size() >= 12) break;
      }
    }
    if (out.isEmpty() && key.length() >= 2) {
      for (Map.Entry<String, String[]> e :
          ((TreeMap<String, String[]>) m).tailMap(key, true).entrySet()) {
        if (!e.getKey().startsWith(key)) break;
        if (e.getKey().length() > key.length() && e.getValue().length > 0) out.add(e.getValue()[0]);
        if (out.size() >= 8) break;
      }
    }
    return out.toArray(new String[out.size()]);
  }

  /** Frequency-weighted word segmentation for continuous pinyin, e.g. wo+yao+chi+fan -> 我要吃饭. */
  private static String compose(String key) {
    Map<String, String[]> m = table;
    if (m == null) return null;
    int n = key.length();
    if (n < 2 || n > 80) return null;
    double[] dp = new double[n + 1];
    Arrays.fill(dp, -1e100);
    int[] prev = new int[n + 1], count = new int[n + 1];
    dp[0] = 0;
    double total = Math.log(totalWords);
    for (int end = 1; end <= n; end++) {
      for (int start = Math.max(0, end - 28); start < end; start++) {
        if (dp[start] < -1e90) continue;
        String part = key.substring(start, end);
        String[] v = m.get(part);
        if (v == null || v.length == 0) continue;
        Integer f = scores == null ? null : scores.get(part);
        double score = f == null ? 20d : f.doubleValue();
        if (score < 1) score = 1;
        double val = dp[start] + Math.log(score) - total;
        if (val > dp[end]) {
          dp[end] = val;
          prev[end] = start;
          count[end] = count[start] + 1;
        }
      }
    }
    if (dp[n] < -1e90 || count[n] < 2) return null;
    StringBuilder b = new StringBuilder();
    int at = n;
    while (at > 0) {
      int s = prev[at];
      String[] v = m.get(key.substring(s, at));
      b.append(v[0]);
      at = s;
    }
    return b.reverse().toString();
  }

  private static synchronized TreeMap<String, String[]> load(Context ctx) {
    if (table != null) return table;
    TreeMap<String, String[]> m = new TreeMap<String, String[]>();
    HashMap<String, Integer> sc = new HashMap<String, Integer>();
    try (InputStream in = ctx.getAssets().open("py4.tsv");
        BufferedReader br =
            new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 16384)) {
      String line;
      while ((line = br.readLine()) != null) {
        int t = line.indexOf('\t');
        if (t <= 0 || t == line.length() - 1) continue;
        String[] w = line.substring(t + 1).split(" ");
        if (w.length > 0) m.put(line.substring(0, t), w);
      }
    } catch (Exception ignored) {
    }
    try (InputStream in = ctx.getAssets().open("py4score.tsv");
        BufferedReader br =
            new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 16384)) {
      String line;
      while ((line = br.readLine()) != null) {
        int t = line.indexOf('\t');
        if (t <= 0 || t == line.length() - 1) continue;
        String k = line.substring(0, t);
        try {
          int v = Integer.parseInt(line.substring(t + 1));
          if (k.startsWith("#")) {
            if (k.equals("#total") && v > 1000) totalWords = v;
          } else sc.put(k, v);
        } catch (Exception ignored) {
        }
      }
    } catch (Exception ignored) {
    }
    scores = sc;
    table = m;
    return table;
  }
}
