package com.sohu.inputmethod.sogou;

import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.webkit.*;

final class WebViewClientExt extends WebViewClient {
  interface Callbacks {
    boolean web(Uri uri);

    void error(int code);

    void http(int code);

    void ssl();

    void started(String url);

    void finished();
  }

  final Callbacks callbacks;

  WebViewClientExt(Callbacks c) {
    callbacks = c;
  }

  @Override
  public boolean shouldOverrideUrlLoading(WebView v, String url) {
    return callbacks.web(Uri.parse(url));
  }

  @Override
  public void onReceivedError(WebView v, int code, String d, String url) {
    if (v.getUrl() == null || url == null || url.equals(v.getUrl())) callbacks.error(code);
  }

  @Override
  public void onReceivedSslError(WebView v, SslErrorHandler handler, SslError error) {
    handler.cancel();
    callbacks.ssl();
  }

  @Override
  public void onPageStarted(WebView v, String url, Bitmap favicon) {
    callbacks.started(url);
  }

  @Override
  public void onPageFinished(WebView v, String url) {
    callbacks.finished();
  }
}
