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
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private static final String UPDATE_FILE = "app_update.html";
    private static final String PREF_UPDATE_VERSION = "update_version";
    private WebView web;

    /* Версия веб-части внутри APK (APP_VERSION из index.html). */
    private String bundledVersion = "0";
    private String updateVersion = "0";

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
        loadApp();
    }

    /* ─── Запуск: обновлённая веб-часть (если новее) или встроенная ─── */
    private void loadApp() {
        String html = null;
        try {
            String bundled = readAsset("index.html");
            bundledVersion = versionOf(bundled);
            File file = new File(getFilesDir(), UPDATE_FILE);
            if (file.isFile()) {
                String saved = readFile(file);
                String ver = versionOf(saved);
                updateVersion = getSharedPreferences("app", MODE_PRIVATE)
                        .getString(PREF_UPDATE_VERSION, "0");
                boolean valid = saved.length() > 20000 && saved.contains("</html>")
                        && saved.contains("<title>") && saved.contains("</body>");
                if (valid && compareVersion(ver, bundledVersion) > 0) {
                    html = saved;
                } else {
                    // обновление старше встроенного (или битое) — убираем
                    file.delete();
                }
            }
            if (html == null) html = bundled;
        } catch (Exception e) {
            try { html = readAsset("index.html"); } catch (Exception ignored) { }
        }
        // Один и тот же origin file:///android_asset/ — localStorage и настройки сохраняются
        web.loadDataWithBaseURL("file:///android_asset/", html == null ? "" : html,
                "text/html", "UTF-8", null);
    }

    private String readAsset(String name) throws Exception {
        InputStream in = getAssets().open(name);
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        String line;
        while ((line = r.readLine()) != null) sb.append(line).append('\n');
        r.close();
        return sb.toString();
    }

    private String readFile(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        String line;
        while ((line = r.readLine()) != null) sb.append(line).append('\n');
        r.close();
        return sb.toString();
    }

    private static final Pattern VERSION_RE =
            Pattern.compile("APP_VERSION\\s*=\\s*['\"]([^'\"]+)['\"]");

    private String versionOf(String html) {
        if (html == null) return "0";
        Matcher m = VERSION_RE.matcher(html);
        return m.find() ? m.group(1) : "0";
    }

    private static int compareVersion(String a, String b) {
        String[] x = a.split("[^0-9]+");
        String[] y = b.split("[^0-9]+");
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = 0, yi = 0;
            try { if (i < x.length && !x[i].isEmpty()) xi = Integer.parseInt(x[i]); } catch (Exception ignored) { }
            try { if (i < y.length && !y[i].isEmpty()) yi = Integer.parseInt(y[i]); } catch (Exception ignored) { }
            if (xi != yi) return xi > yi ? 1 : -1;
        }
        return 0;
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

        /* Сохраняет скачанную веб-часть. Применится при следующем запуске.
           Возвращает "ok", "bad" (невалидный файл) или "older" (не новее текущей). */
        @JavascriptInterface
        public String installUpdate(final String html, final String version) {
            try {
                if (html == null || html.length() < 20000 || !html.contains("</html>")
                        || !html.contains("<title>") || !html.contains("</body>"))
                    return "bad";
                String inner = versionOf(html);
                if (inner.equals("0") || !html.contains("APP_VERSION"))
                    return "bad";
                String ver = (version == null || version.isEmpty()) ? inner : version;
                if (!ver.equals(inner)) return "bad";
                if (compareVersion(ver, bundledVersion) <= 0) return "older";
                File dir = getFilesDir();
                File tmp = new File(dir, UPDATE_FILE + ".tmp");
                File dst = new File(dir, UPDATE_FILE);
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(html.getBytes("UTF-8"));
                    out.getFD().sync();
                }
                if (dst.exists() && !dst.delete()) {
                    tmp.delete();
                    return "bad";
                }
                if (!tmp.renameTo(dst)) {
                    tmp.delete();
                    return "bad";
                }
                getSharedPreferences("app", MODE_PRIVATE).edit()
                        .putString(PREF_UPDATE_VERSION, ver).apply();
                updateVersion = ver;
                return "ok";
            } catch (Exception e) {
                return "bad";
            }
        }
    }
}
