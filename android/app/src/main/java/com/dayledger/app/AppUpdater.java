package com.dayledger.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class AppUpdater {

    private static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/AllThanksToMe/dayledger-pwa/releases/latest";

    public static String getCurrentVersionName(Activity activity) {
        try {
            PackageInfo info = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            return info.versionName != null ? info.versionName : "1.0.0";
        } catch (Exception e) {
            return "1.0.0";
        }
    }

    public static void checkForUpdate(final Activity activity, final boolean silentIfUpToDate) {
        if (!silentIfUpToDate) {
            activity.runOnUiThread(() ->
                    Toast.makeText(activity, "Checking GitHub for updates...", Toast.LENGTH_SHORT).show()
            );
        }

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(LATEST_RELEASE_API);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "DayLedger-Android/" + getCurrentVersionName(activity));

                int code = conn.getResponseCode();
                if (code != 200) {
                    if (!silentIfUpToDate) {
                        final String msg = code == 404
                                ? "No GitHub release published yet."
                                : "Update check failed (HTTP " + code + ")";
                        activity.runOnUiThread(() -> Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show());
                    }
                    return;
                }

                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line);
                    }
                }

                JSONObject rel = new JSONObject(sb.toString());
                final String tagName = rel.optString("tag_name", "").trim();
                final String cleanRemote = tagName.startsWith("v") || tagName.startsWith("V")
                        ? tagName.substring(1)
                        : tagName;
                final String currentVer = getCurrentVersionName(activity);
                final String body = rel.optString("body", "");

                String apkUrl = null;
                String apkName = "DayLedger-" + tagName + ".apk";
                JSONArray assets = rel.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) continue;
                        String name = a.optString("name", "");
                        if (name.endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "");
                            apkName = name;
                            break;
                        }
                    }
                }

                if (cleanRemote.isEmpty() || apkUrl == null || apkUrl.isEmpty()) {
                    if (!silentIfUpToDate) {
                        activity.runOnUiThread(() ->
                                Toast.makeText(activity, "No APK found in latest release.", Toast.LENGTH_SHORT).show()
                        );
                    }
                    return;
                }

                boolean isNewer = compareVersions(cleanRemote, currentVer) > 0;
                if (!isNewer) {
                    if (!silentIfUpToDate) {
                        activity.runOnUiThread(() ->
                                new AlertDialog.Builder(activity)
                                        .setTitle("Up to Date")
                                        .setMessage("You're running the latest version of DayLedger (v" + currentVer + ").")
                                        .setPositiveButton("OK", null)
                                        .show()
                        );
                    }
                    return;
                }

                final String finalApkUrl = apkUrl;
                final String finalApkName = apkName;
                final String notes = body.length() > 400 ? body.substring(0, 400) + "..." : body;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing()) return;
                    String msg = "Installed: v" + currentVer + "\nLatest: v" + cleanRemote
                            + (notes.isEmpty() ? "" : "\n\n" + notes);
                    new AlertDialog.Builder(activity)
                            .setTitle("Update Available (" + tagName + ")")
                            .setMessage(msg)
                            .setPositiveButton("Download & Install", (d, w) -> downloadAndInstall(activity, finalApkUrl, finalApkName))
                            .setNegativeButton("Later", null)
                            .show();
                });

            } catch (Exception e) {
                if (!silentIfUpToDate) {
                    activity.runOnUiThread(() ->
                            Toast.makeText(activity, "Update check failed: " + e.getMessage(), Toast.LENGTH_SHORT).show()
                    );
                }
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private static void downloadAndInstall(final Activity activity, final String apkUrl, final String apkName) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "Allow installing updates from DayLedger, then tap Download again.", Toast.LENGTH_LONG).show();
            Intent permIntent = new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())
            );
            activity.startActivity(permIntent);
            return;
        }

        Toast.makeText(activity, "Downloading " + apkName + "...", Toast.LENGTH_LONG).show();

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                File dir = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir == null) dir = activity.getFilesDir();
                if (!dir.exists()) dir.mkdirs();
                File outFile = new File(dir, apkName);

                URL url = new URL(apkUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("User-Agent", "DayLedger-Android/" + getCurrentVersionName(activity));

                int status = conn.getResponseCode();
                if (status != 200) {
                    throw new Exception("HTTP " + status);
                }

                try (InputStream is = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[8192];
                    int len;
                    while ((len = is.read(buf)) != -1) {
                        fos.write(buf, 0, len);
                    }
                    fos.flush();
                }

                activity.runOnUiThread(() -> {
                    try {
                        Uri uri = FileProvider.getUriForFile(
                                activity,
                                activity.getPackageName() + ".fileprovider",
                                outFile
                        );
                        Intent installIntent = new Intent(Intent.ACTION_VIEW);
                        installIntent.setDataAndType(uri, "application/vnd.android.package-archive");
                        installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                        activity.startActivity(installIntent);
                    } catch (Exception e) {
                        Toast.makeText(activity, "Could not launch installer: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });

            } catch (Exception e) {
                activity.runOnUiThread(() ->
                        Toast.makeText(activity, "Download failed: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private static int compareVersions(String remote, String local) {
        String[] rParts = remote.replaceAll("[^0-9.]", "").split("\\.");
        String[] lParts = local.replaceAll("[^0-9.]", "").split("\\.");
        int max = Math.max(rParts.length, lParts.length);
        for (int i = 0; i < max; i++) {
            int r = i < rParts.length && !rParts[i].isEmpty() ? parseSafeInt(rParts[i]) : 0;
            int l = i < lParts.length && !lParts[i].isEmpty() ? parseSafeInt(lParts[i]) : 0;
            if (r != l) return Integer.compare(r, l);
        }
        return 0;
    }

    private static int parseSafeInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }
}
