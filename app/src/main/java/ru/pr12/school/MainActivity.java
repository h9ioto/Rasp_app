package ru.pr12.school;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0E1414);
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        setContentView(web);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.getSettings().setAllowFileAccessFromFileURLs(true);
        web.getSettings().setAllowUniversalAccessFromFileURLs(true);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        web.getSettings().setSupportZoom(false);
        web.getSettings().setBuiltInZoomControls(false);
        web.setLongClickable(false);
        web.setHapticFeedbackEnabled(false);
        web.setOnLongClickListener(v -> true);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.__back&&window.__back()", v -> {
            if (!"true".equals(v)) finish();
        });
    }

    class Bridge {
        @JavascriptInterface
        public void get(final int id, final String url) {
            new Thread(() -> {
                String out;
                try {
                    if (!url.startsWith("http")) throw new Exception("bad url");
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    int code = c.getResponseCode();
                    InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
                    StringBuilder sb = new StringBuilder();
                    if (in != null) {
                        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
                        String line;
                        while ((line = r.readLine()) != null) sb.append(line).append('\n');
                    }
                    out = "{\"c\":" + code + ",\"b\":" + JSONObject.quote(sb.toString()) + "}";
                } catch (Exception e) {
                    out = "{\"c\":0,\"b\":\"\"}";
                }
                final String res = out;
                runOnUiThread(() -> web.evaluateJavascript(
                        "window.__r(" + id + "," + JSONObject.quote(res) + ")", null));
            }).start();
        }

        @JavascriptInterface
        public void post(final int id, final String url, final String body) {
            new Thread(() -> {
                String out;
                try {
                    if (!url.startsWith("http")) throw new Exception("bad url");
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setRequestMethod("POST");
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    byte[] data = body == null ? new byte[0] : body.getBytes("UTF-8");
                    c.setFixedLengthStreamingMode(data.length);
                    try (OutputStream os = c.getOutputStream()) {
                        os.write(data);
                    }
                    int code = c.getResponseCode();
                    InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
                    StringBuilder sb = new StringBuilder();
                    if (in != null) {
                        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
                        String line;
                        while ((line = r.readLine()) != null) sb.append(line).append('\n');
                    }
                    out = "{\"c\":" + code + ",\"b\":" + JSONObject.quote(sb.toString()) + "}";
                } catch (Exception e) {
                    out = "{\"c\":0,\"b\":\"\"}";
                }
                final String res = out;
                runOnUiThread(() -> web.evaluateJavascript(
                        "window.__r(" + id + "," + JSONObject.quote(res) + ")", null));
            }).start();
        }

        @JavascriptInterface
        public void setBars(final String bg, final String nav, final boolean light) {
            runOnUiThread(() -> {
                try {
                    int c = Color.parseColor(bg);
                    web.setBackgroundColor(c);
                    getWindow().setStatusBarColor(c);
                    View d = getWindow().getDecorView();
                    int flags = d.getSystemUiVisibility();
                    int mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= 26) {
                        mask |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                        getWindow().setNavigationBarColor(Color.parseColor(nav));
                    }
                    d.setSystemUiVisibility(light ? (flags | mask) : (flags & ~mask));
                } catch (IllegalArgumentException ignored) {
                }
            });
        }

        @JavascriptInterface
        public void open(String url) {
            if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                }
            }
        }
    }
}
