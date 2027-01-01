package com.dayledger.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends AppCompatActivity {

    private static final String ASSET_ORIGIN = "https://appassets.androidplatform.net";
    private static final String START_URL = ASSET_ORIGIN + "/assets/www/index.html";
    private static final String CHANNEL_ID = "dayledger_reminders";

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private final AtomicInteger notifId = new AtomicInteger(100);

    private final ActivityResultLauncher<Intent> fileChooserLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (filePathCallback == null) return;
                Uri[] uris = null;
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    if (data.getData() != null) {
                        uris = new Uri[]{data.getData()};
                    } else if (data.getClipData() != null) {
                        int count = data.getClipData().getItemCount();
                        uris = new Uri[count];
                        for (int i = 0; i < count; i++) {
                            uris[i] = data.getClipData().getItemAt(i).getUri();
                        }
                    }
                }
                filePathCallback.onReceiveValue(uris);
                filePathCallback = null;
            });

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (webView != null) {
                    String status = granted ? "granted" : "denied";
                    webView.post(() -> webView.evaluateJavascript(
                            "window.__dlNotifResolve && window.__dlNotifResolve('" + status + "');",
                            null
                    ));
                }
            });

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        createNotificationChannel();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#080d18"));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#080d18"));
        root.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom);
            return insets;
        });

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");

        final WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String url = uri.toString();
                if (url.startsWith(ASSET_ORIGIN)) {
                    return false;
                }
                if (url.startsWith("http://") || url.startsWith("https://")
                        || url.startsWith("mailto:") || url.startsWith("tel:")) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) {
                    }
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectAndroidPolyfills(view);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                try {
                    Intent intent = params.createIntent();
                    fileChooserLauncher.launch(intent);
                    return true;
                } catch (Exception e) {
                    filePathCallback = null;
                    Toast.makeText(MainActivity.this, "No file picker available", Toast.LENGTH_SHORT).show();
                    return false;
                }
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            if (url != null && url.startsWith("http")) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                }
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView != null && webView.canGoBack()) {
                    webView.goBack();
                } else {
                    finish();
                }
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(START_URL);
            AppUpdater.checkForUpdate(this, true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            applyPendingWidgetToggles(webView);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            webView.saveState(outState);
        }
    }

    private void injectAndroidPolyfills(WebView view) {
        String js = "(function(){"
                + "if(window.__dlAndroidReady) return; window.__dlAndroidReady=true;"
                // Native Notification bridge
                + "function DLNotification(title, opts){"
                + "  if(window.AndroidBridge && DLNotification.permission==='granted'){"
                + "    window.AndroidBridge.showNotification(String(title||'DayLedger'), String((opts&&opts.body)||''));"
                + "  }"
                + "}"
                + "Object.defineProperty(DLNotification,'permission',{get:function(){"
                + "  return (window.AndroidBridge && window.AndroidBridge.hasNotificationPermission()) ? 'granted' : 'default';"
                + "}});"
                + "DLNotification.requestPermission=function(cb){"
                + "  return new Promise(function(resolve){"
                + "    window.__dlNotifResolve=function(s){ if(cb) cb(s); resolve(s); };"
                + "    if(window.AndroidBridge) window.AndroidBridge.requestNotificationPermission();"
                + "    else { if(cb) cb('denied'); resolve('denied'); }"
                + "  });"
                + "};"
                + "window.Notification = DLNotification;"
                // Blob download bridge (for JSON backup export)
                + "var origClick = HTMLAnchorElement.prototype.click;"
                + "HTMLAnchorElement.prototype.click = function(){"
                + "  if(this.download && this.href && this.href.indexOf('blob:')===0 && window.AndroidBridge){"
                + "    var fname = this.download || 'dayledger-backup.json';"
                + "    fetch(this.href).then(function(r){return r.text();}).then(function(t){"
                + "      window.AndroidBridge.saveTextFile(fname, t);"
                + "    }).catch(function(){ origClick.call(this); }.bind(this));"
                + "    return;"
                + "  }"
                + "  return origClick.apply(this, arguments);"
                + "};"
                // Widget & profile sync bridge (mirror DayLedger state & user profiles into Android SharedPreferences)
                + "var DL_KEY = 'dayledger_tasks_pro_v3';"
                + "var DL_PROFS = 'dayledger_profiles_v1';"
                + "var origSetItem = Storage.prototype.setItem;"
                + "Storage.prototype.setItem = function(k, v){"
                + "  origSetItem.apply(this, arguments);"
                + "  if(this===window.localStorage && window.AndroidBridge){"
                + "    if(k===DL_KEY && window.AndroidBridge.syncState){ try { window.AndroidBridge.syncState(String(v)); } catch(e){} }"
                + "    if((k===DL_PROFS || (k && k.indexOf('dayledger_user_state_')===0)) && window.AndroidBridge.saveKv){ try { window.AndroidBridge.saveKv(String(k), String(v)); } catch(e){} }"
                + "  }"
                + "};"
                + "try {"
                + "  var initVal = window.localStorage.getItem(DL_KEY);"
                + "  if(initVal && window.AndroidBridge && window.AndroidBridge.syncState){"
                + "    window.AndroidBridge.syncState(String(initVal));"
                + "  }"
                + "  if(!window.localStorage.getItem(DL_PROFS) && window.AndroidBridge && window.AndroidBridge.loadKv){"
                + "    var restoredProfs = window.AndroidBridge.loadKv(DL_PROFS);"
                + "    if(restoredProfs){ origSetItem.call(window.localStorage, DL_PROFS, restoredProfs); }"
                + "  }"
                + "} catch(e){}"
                // Inject 'Check for App Update' button right above #resetBlankBtn in Backup modal
                + "try {"
                + "  var resetBtn = document.getElementById('resetBlankBtn');"
                + "  if(resetBtn && !document.getElementById('dlCheckUpdateBtn') && window.AndroidBridge && window.AndroidBridge.checkForUpdates){"
                + "    var ver = window.AndroidBridge.getAppVersion ? window.AndroidBridge.getAppVersion() : '';"
                + "    var updBtn = document.createElement('button');"
                + "    updBtn.type = 'button';"
                + "    updBtn.id = 'dlCheckUpdateBtn';"
                + "    updBtn.className = 'w-full py-2.5 rounded-lg text-xs font-semibold text-white text-center block cursor-pointer';"
                + "    updBtn.style.backgroundColor = '#0d9488';"
                + "    updBtn.style.marginBottom = '8px';"
                + "    updBtn.textContent = 'Check for App Update' + (ver ? ' (v' + ver + ')' : '');"
                + "    updBtn.addEventListener('click', function(){ window.AndroidBridge.checkForUpdates(); });"
                + "    resetBtn.parentNode.insertBefore(updBtn, resetBtn);"
                + "  }"
                + "} catch(e){}"
                + "})();";
        view.evaluateJavascript(js, null);
        applyPendingWidgetToggles(view);
    }

    private void applyPendingWidgetToggles(WebView view) {
        String pendingJson = WidgetStore.consumePendingTogglesJson(this);
        if (pendingJson == null || "[]".equals(pendingJson)) return;
        String safeJs = pendingJson.replace("\\", "\\\\").replace("'", "\\'");
        String js = "(function(){"
                + "try {"
                + "  var toggles = JSON.parse('" + safeJs + "');"
                + "  if(!toggles || !toggles.length) return;"
                + "  var key = 'dayledger_tasks_pro_v3';"
                + "  var raw = localStorage.getItem(key);"
                + "  if(!raw) return;"
                + "  var data = JSON.parse(raw);"
                + "  if(!data || !Array.isArray(data.tasks)) return;"
                + "  var changed = false;"
                + "  toggles.forEach(function(tg){"
                + "    var t = data.tasks.find(function(x){ return x.id === tg.id; });"
                + "    if(t){ t.completed = !!tg.completed; t.completedDate = tg.completedDate || ''; changed = true; }"
                + "  });"
                + "  if(changed){"
                + "    localStorage.setItem(key, JSON.stringify(data));"
                + "    location.reload();"
                + "  }"
                + "} catch(e){}"
                + "})();";
        view.evaluateJavascript(js, null);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "DayLedger Reminders",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Timed task reminders from DayLedger");
            channel.enableVibration(true);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    public class AndroidBridge {

        @JavascriptInterface
        public boolean hasNotificationPermission() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
            }
            return NotificationManagerCompat.from(MainActivity.this).areNotificationsEnabled();
        }

        @JavascriptInterface
        public void requestNotificationPermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (hasNotificationPermission()) {
                        webView.evaluateJavascript("window.__dlNotifResolve && window.__dlNotifResolve('granted');", null);
                    } else {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                    }
                } else {
                    String status = hasNotificationPermission() ? "granted" : "denied";
                    webView.evaluateJavascript("window.__dlNotifResolve && window.__dlNotifResolve('" + status + "');", null);
                }
            });
        }

        @JavascriptInterface
        public void showNotification(String title, String body) {
            runOnUiThread(() -> {
                if (!hasNotificationPermission()) return;
                Intent launchIntent = new Intent(MainActivity.this, MainActivity.class);
                launchIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent pi = PendingIntent.getActivity(
                        MainActivity.this,
                        0,
                        launchIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                NotificationCompat.Builder builder = new NotificationCompat.Builder(MainActivity.this, CHANNEL_ID)
                        .setSmallIcon(R.mipmap.ic_launcher)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .setContentIntent(pi);
                try {
                    NotificationManagerCompat.from(MainActivity.this).notify(notifId.getAndIncrement(), builder.build());
                } catch (SecurityException ignored) {
                }
            });
        }

        @JavascriptInterface
        public void syncState(String json) {
            WidgetStore.saveStateJson(MainActivity.this, json);
        }

        @JavascriptInterface
        public void saveKv(String key, String value) {
            if (key == null || value == null) return;
            getSharedPreferences("dayledger_user_backup", MODE_PRIVATE)
                    .edit()
                    .putString(key, value)
                    .apply();
        }

        @JavascriptInterface
        public String loadKv(String key) {
            if (key == null) return "";
            return getSharedPreferences("dayledger_user_backup", MODE_PRIVATE)
                    .getString(key, "");
        }

        @JavascriptInterface
        public String getAppVersion() {
            return AppUpdater.getCurrentVersionName(MainActivity.this);
        }

        @JavascriptInterface
        public void checkForUpdates() {
            AppUpdater.checkForUpdate(MainActivity.this, false);
        }

        @JavascriptInterface
        public void saveTextFile(String fileName, String content) {
            runOnUiThread(() -> {
                String safeName = (fileName == null || fileName.trim().isEmpty())
                        ? "dayledger-backup.json"
                        : fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
                byte[] bytes = (content == null ? "" : content).getBytes(StandardCharsets.UTF_8);
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ContentValues values = new ContentValues();
                        values.put(MediaStore.MediaColumns.DISPLAY_NAME, safeName);
                        values.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
                        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                        Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                        if (uri != null) {
                            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                                if (os != null) {
                                    os.write(bytes);
                                    os.flush();
                                }
                            }
                        }
                    } else {
                        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                        if (!downloads.exists()) downloads.mkdirs();
                        File out = new File(downloads, safeName);
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            fos.write(bytes);
                            fos.flush();
                        }
                    }
                    Toast.makeText(MainActivity.this, "Saved to Downloads/" + safeName, Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Export failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            });
        }
    }
}
