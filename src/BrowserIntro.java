package com.sohu.inputmethod.sogou;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.util.Random;

/** Lightweight one-shot browser intro screen. */
final class BrowserIntro {
  private BrowserIntro() {}

  static void show(final Context ctx, final FrameLayout parent) {
    if (parent == null) return;
    final FrameLayout overlay = new FrameLayout(ctx);
    GradientDrawable bg =
        new GradientDrawable(
            GradientDrawable.Orientation.TL_BR, new int[] {0xffedf6ff, 0xfffff6f2, 0xffe9f9ff});
    overlay.setBackgroundDrawable(bg);
    overlay.setClickable(true);
    final Art art = new Art(ctx);
    overlay.addView(art, new FrameLayout.LayoutParams(-1, -1));

    LinearLayout content = new LinearLayout(ctx);
    content.setOrientation(LinearLayout.VERTICAL);
    content.setGravity(Gravity.CENTER_HORIZONTAL);
    content.addView(new Space(ctx), new LinearLayout.LayoutParams(1, 0, 0.245f));
    TextView brand = new TextView(ctx);
    brand.setText("ColorOS");
    brand.setTextSize(54);
    brand.setTextColor(0xff0b0d12);
    brand.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
    brand.setGravity(Gravity.CENTER);
    brand.setLetterSpacing(0.01f);

    content.addView(brand, new LinearLayout.LayoutParams(-2, -2));
    content.addView(new Space(ctx), new LinearLayout.LayoutParams(1, 0, 0.205f));
    TextView ready = new TextView(ctx);
    ready.setText("一切准备就绪");
    ready.setTextSize(20);
    ready.setTextColor(0xff101216);
    ready.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    ready.setGravity(Gravity.CENTER);
    content.addView(ready, new LinearLayout.LayoutParams(-2, -2));
    float dm = ctx.getResources().getDisplayMetrics().density;
    content.addView(new Space(ctx), new LinearLayout.LayoutParams(1, Math.round(dm * 34)));
    final TextView arrow = new TextView(ctx);
    arrow.setText("→");
    arrow.setTextSize(30);
    arrow.setTextColor(0xff16181d);
    arrow.setGravity(Gravity.CENTER);
    arrow.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
    GradientDrawable pill = new GradientDrawable();
    pill.setColor(0xffffffff);
    pill.setCornerRadius(dm * 42);
    arrow.setBackgroundDrawable(pill);
    if (Build.VERSION.SDK_INT >= 21) arrow.setElevation(dm * 8);
    content.addView(
        arrow, new LinearLayout.LayoutParams(Math.round(dm * 176), Math.round(dm * 72)));
    TextView hint = new TextView(ctx);
    hint.setText("轻触进入浏览器");
    hint.setTextSize(11);
    hint.setTextColor(0x88101216);
    hint.setGravity(Gravity.CENTER);
    LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-2, -2);
    hp.topMargin = Math.round(dm * 12);
    content.addView(hint, hp);
    content.addView(new Space(ctx), new LinearLayout.LayoutParams(1, 0, 0.16f));
    overlay.addView(content, new FrameLayout.LayoutParams(-1, -1));
    brand.setAlpha(0f);
    brand.setTranslationY(dm * 18);
    brand
        .animate()
        .alpha(1f)
        .translationY(0)
        .setStartDelay(180)
        .setDuration(650)
        .setInterpolator(new android.view.animation.DecelerateInterpolator())
        .start();
    ready.setAlpha(0f);
    ready.setTranslationY(dm * 12);
    ready
        .animate()
        .alpha(1f)
        .translationY(0)
        .setStartDelay(380)
        .setDuration(550)
        .setInterpolator(new android.view.animation.DecelerateInterpolator())
        .start();
    arrow.setAlpha(0f);
    arrow.setScaleX(0.82f);
    arrow.setScaleY(0.82f);
    arrow
        .animate()
        .alpha(1f)
        .scaleX(1f)
        .scaleY(1f)
        .setStartDelay(620)
        .setDuration(520)
        .setInterpolator(new android.view.animation.OvershootInterpolator(1.3f))
        .start();
    hint.setAlpha(0f);
    hint.animate().alpha(1f).setStartDelay(900).setDuration(400).start();

    final boolean[] closing = {false};
    final Runnable close =
        new Runnable() {
          public void run() {
            if (closing[0]) return;
            closing[0] = true;
            art.stop();

            overlay
                .animate()
                .alpha(0f)
                .setDuration(320)
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(
                    new Runnable() {
                      public void run() {
                        if (overlay.getParent() == parent) parent.removeView(overlay);

                      }
                    })
                .start();
          }
        };
    arrow.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            close.run();
          }
        });
    overlay.setAlpha(0f);
    overlay.animate().alpha(1f).setDuration(360).start();
    parent.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    overlay.postDelayed(
        new Runnable() {
          public void run() {
            close.run();
          }
        },
        5600);
  }

  static final class Art extends View implements Runnable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Random rnd = new Random(20261231);
    private boolean running = false, starts = false;
    private float[] px, py, sz, phase, rot;
    private int[] colors;
    private final int[] palette = {
      0xffff5fa2, 0xffffa31a, 0xffff4d58, 0xff54b6ff, 0xff2f6cf6, 0xffffb7dc, 0xff39d5c8, 0xffffcf3f
    };
    private long origin;

    Art(Context c) {
      super(c);
    }

    void stop() {
      running = false;
      removeCallbacks(this);
    }

    @Override
    protected void onAttachedToWindow() {
      super.onAttachedToWindow();
      if (!starts) {
        starts = true;
        init();
      }
      running = true;
      origin = android.os.SystemClock.uptimeMillis();
      postOnAnimation(this);
    }

    @Override
    protected void onDetachedFromWindow() {
      running = false;
      removeCallbacks(this);
      super.onDetachedFromWindow();
    }

    private void init() {
      int n = 54;
      px = new float[n];
      py = new float[n];
      sz = new float[n];
      phase = new float[n];
      rot = new float[n];
      colors = new int[n];
      for (int i = 0; i < n; i++) {
        px[i] = rnd.nextFloat();
        py[i] = rnd.nextFloat();
        sz[i] = 0.6f + rnd.nextFloat() * 1.4f;
        phase[i] = rnd.nextFloat() * 6.28f;
        rot[i] = rnd.nextFloat() * 3.14f;
        colors[i] = palette[rnd.nextInt(palette.length)];
      }
    }

    public void run() {
      if (!running) return;
      invalidate();
      postOnAnimation(this);
    }

    @Override
    protected void onDraw(Canvas canvas) {
      super.onDraw(canvas);
      float w = getWidth(), h = getHeight();
      if (w <= 0 || h <= 0) return;
      float den = getResources().getDisplayMetrics().density;
      long now = android.os.SystemClock.uptimeMillis() - origin;
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeWidth(2.6f * den);
      drawBurst(canvas, w, h, den, 0.50f, 0.27f, w * 0.115f, 0xffff4fa8, 0xff8f6bff, 210f, now);
      drawBurst(canvas, w, h, den, 0.50f, 0.66f, w * 0.105f, 0xff3178ff, 0xff50b8ff, 40f, now);
      drawBurst(canvas, w, h, den, 0.37f, 0.43f, w * 0.055f, 0xffff8a3d, 0xffff4d5e, 130f, now);
      p.setStyle(Paint.Style.FILL);
      for (int i = 0; i < px.length; i++) {
        float x = px[i] * w + ((float) Math.sin(now / 900f + phase[i]) * 10f * den);
        float y = py[i] * h + ((float) Math.cos(now / 1100f + phase[i]) * 8f * den);
        int alpha = 150 + ((int) (70 * Math.sin(now / 280f + phase[i])));
        int col = (colors[i] & 0x00ffffff) | (Math.max(60, Math.min(240, alpha)) << 24);
        p.setColor(col);
        float s = sz[i] * den;
        if (i % 5 == 0) {
          canvas.save();
          canvas.rotate(rot[i] * 57.3f + now / 15f, x, y);
          canvas.drawRect(x - s * 2.2f, y - s * 2.2f, x + s * 2.2f, y + s * 2.2f, p);
          canvas.restore();
        } else canvas.drawCircle(x, y, s, p);
      }
    }

    private void drawBurst(
        Canvas c,
        float w,
        float h,
        float den,
        float cx0,
        float cy0,
        float reach,
        int col1,
        int col2,
        float startDeg,
        long now) {
      float cx = w * cx0, cy = h * cy0;
      float cyc = 3900f;
      float t = (now % cyc) / cyc;
      for (int i = 0; i < 14; i++) {
        float delay = (i % 4) * 0.055f;
        float q = t - delay;
        if (q < 0) q += 1f;
        float grow = Math.min(1f, q / 0.42f);
        if (grow <= 0) continue;
        float fade = Math.max(0f, 1f - Math.max(0f, (q - 0.55f) / 0.45f));
        if (fade <= 0) continue;
        float ang = (startDeg + i * 360f / 14f + ((i % 3) * 4f)) * 0.0174533f;
        float inner = reach * (0.18f + 0.58f * grow), outer = reach * (0.55f + 0.45f * grow);
        float sx = cx + (float) Math.cos(ang) * inner, sy = cy + (float) Math.sin(ang) * inner;
        float ex = cx + (float) Math.cos(ang) * outer, ey = cy + (float) Math.sin(ang) * outer;
        float bend = ((i % 2 == 0) ? 1f : -1f) * 0.22f;
        path.reset();
        path.moveTo(sx, sy);
        float midx = (sx + ex) / 2 + (-(ey - sy)) * bend, midy = (sy + ey) / 2 + ((ex - sx)) * bend;
        path.quadTo(midx, midy, ex, ey);
        int col = (i % 3 == 0 ? col1 : col2);
        p.setColor(col);
        p.setAlpha((int) (205 * fade));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth((i % 2 == 0 ? 3.1f : 2.2f) * den);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(ex, ey, 1.7f * den, p);
      }
      p.setAlpha(255);
      p.setStyle(Paint.Style.FILL);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(1.4f * den);
      p.setColor(0x88ff9d3c);
      c.drawCircle(cx - reach * 0.92f, cy + reach * 0.55f, reach * 0.055f, p);
      p.setStyle(Paint.Style.FILL);
    }
  }
}
