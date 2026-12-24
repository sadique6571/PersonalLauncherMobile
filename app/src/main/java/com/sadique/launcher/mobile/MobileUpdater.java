package com.sadique.launcher.mobile;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Checks GitHub Releases and hands verified signed APK updates to Android's package installer. */
final class MobileUpdater {
    private static final String RELEASE_API = "https://api.github.com/repos/sadique6571/PersonalLauncherMobile/releases/latest";
    private static final long AUTO_CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L;
    private static final int MAX_APK_BYTES = 64 * 1024 * 1024;
    private static final Object CHECK_LOCK = new Object();
    private static final List<Consumer<CheckResult>> CHECK_CALLBACKS = new ArrayList<>();
    private static boolean checking;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static final class UpdateInfo {
        final int versionCode;
        final String versionName, tag, apkUrl, sha256;
        final long apkSize;
        UpdateInfo(int code, String name, String tag, String url, String digest, long size) {
            versionCode = code; versionName = name; this.tag = tag; apkUrl = url; sha256 = digest; apkSize = size;
        }
    }

    static final class CheckResult {
        final UpdateInfo update;
        final String error;
        CheckResult(UpdateInfo update, String error) { this.update = update; this.error = error; }
    }

    private MobileUpdater() { }

    /** Auto checks are throttled; an explicit settings check always contacts GitHub. */
    static void check(Context context, boolean force, Consumer<CheckResult> callback) {
        Context app = context.getApplicationContext();
        long now = System.currentTimeMillis();
        android.content.SharedPreferences state = app.getSharedPreferences("mobile_updater", Context.MODE_PRIVATE);
        if (!force) {
            long lastSuccess = state.getLong("last_success", 0);
            long lastAttempt = state.getLong("last_attempt", 0);
            long interval = lastSuccess > lastAttempt ? AUTO_CHECK_INTERVAL_MS : 30 * 60 * 1000L;
            long previous = Math.max(lastSuccess, lastAttempt);
            if (now - previous < interval) return;
        }
        synchronized (CHECK_LOCK) {
            if (checking) {
                if (callback != null) CHECK_CALLBACKS.add(callback);
                return;
            }
            checking = true;
            if (callback != null) CHECK_CALLBACKS.add(callback);
        }
        state.edit().putLong("last_attempt", now).apply();
        new Thread(() -> {
            CheckResult result;
            try { result = new CheckResult(findUpdate(app), null); }
            catch (Exception failure) { result = new CheckResult(null, "Could not check GitHub Releases. Check your internet connection."); }
            if (result.error == null) app.getSharedPreferences("mobile_updater", Context.MODE_PRIVATE)
                    .edit().putLong("last_success", System.currentTimeMillis()).apply();
            CheckResult done = result;
            MAIN.post(() -> {
                List<Consumer<CheckResult>> callbacks;
                synchronized (CHECK_LOCK) {
                    checking = false;
                    callbacks = new ArrayList<>(CHECK_CALLBACKS);
                    CHECK_CALLBACKS.clear();
                }
                for (Consumer<CheckResult> listener : callbacks) listener.accept(done);
            });
        }, "mobile-update-check").start();
    }

    private static UpdateInfo findUpdate(Context context) throws Exception {
        JSONObject release = new JSONObject(new String(get(RELEASE_API, 1024 * 1024), java.nio.charset.StandardCharsets.UTF_8));
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null) return null;
        JSONObject metadata = null, apk = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name", "");
            if ("release-info.json".equals(name)) metadata = asset;
            else if ("PersonalLauncherMobile.apk".equals(name)) apk = asset;
        }
        if (metadata == null || apk == null) return null;
        String metadataUrl = safeGitHubUrl(metadata.optString("browser_download_url", ""));
        JSONObject info = new JSONObject(new String(get(metadataUrl, 64 * 1024), java.nio.charset.StandardCharsets.UTF_8));
        if (!context.getPackageName().equals(info.optString("packageName"))) return null;
        int versionCode = info.optInt("versionCode", 0);
        long installed = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode();
        if (versionCode <= installed) return null;
        String url = safeGitHubUrl(apk.optString("browser_download_url", ""));
        long size = apk.optLong("size", 0);
        if (size <= 0 || size > MAX_APK_BYTES) throw new IllegalStateException("APK size is not allowed");
        String digest = info.optString("apkSha256", "").toLowerCase(Locale.ROOT);
        if (digest.startsWith("sha256:")) digest = digest.substring(7);
        if (!digest.matches("[0-9a-f]{64}")) throw new IllegalStateException("Release checksum is missing");
        return new UpdateInfo(versionCode, info.optString("versionName", "7.0"),
                release.optString("tag_name", ""), url, digest, size);
    }

    private static String safeGitHubUrl(String url) {
        if (url == null || !url.startsWith("https://github.com/")) throw new IllegalArgumentException("Unexpected release URL");
        return url;
    }

    private static byte[] get(String address, int limit) throws Exception {
        if (address == null || !address.startsWith("https://")) throw new IllegalArgumentException("HTTPS required");
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(20000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("User-Agent", "PersonalLauncherMobile/7.0");
        connection.setRequestProperty("Accept", "application/vnd.github+json, application/json");
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) throw new IllegalStateException("Release download failed");
            int expected = connection.getContentLength();
            if (expected > limit) throw new IllegalStateException("Response is too large");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(Math.max(1024, expected));
            byte[] block = new byte[8192];
            try (InputStream in = connection.getInputStream()) {
                int count;
                while ((count = in.read(block)) != -1) {
                    if (bytes.size() + count > limit) throw new IllegalStateException("Response is too large");
                    bytes.write(block, 0, count);
                }
            }
            return bytes.toByteArray();
        } finally { connection.disconnect(); }
    }

    /** Downloads, verifies SHA-256, stages the APK, and lets Android handle install confirmation/signature checks. */
    static void downloadAndInstall(Activity activity, UpdateInfo update, Consumer<String> callback) {
        new Thread(() -> {
            int sessionId = -1;
            try {
                File apk = new File(activity.getCacheDir(), "mobile-update-" + update.versionCode + ".apk");
                Exception lastFailure = null;
                for (int attempt = 1; attempt <= 3 && lastFailure == null; attempt++) {
                    try { download(update, apk); }
                    catch (Exception failure) {
                        if (attempt == 3) lastFailure = failure;
                        else Thread.sleep(2000L * attempt);
                    }
                }
                if (lastFailure != null) throw lastFailure;
                android.content.pm.PackageInfo archive = activity.getPackageManager()
                        .getPackageArchiveInfo(apk.getAbsolutePath(), 0);
                if (archive == null || !activity.getPackageName().equals(archive.packageName)
                        || archive.getLongVersionCode() != update.versionCode) {
                    throw new SecurityException("Downloaded APK package or version did not match release metadata");
                }
                PackageInstaller installer = activity.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setSize(update.apkSize);
                params.setAppPackageName(activity.getPackageName());
                sessionId = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(sessionId)) {
                    // Write and CLOSE the stream before commit: committing
                    // with the file still open throws "Files still open".
                    try (FileInputStream in = new FileInputStream(apk);
                         OutputStream out = session.openWrite("base.apk", 0, update.apkSize)) {
                        byte[] block = new byte[32768];
                        int count;
                        while ((count = in.read(block)) != -1) out.write(block, 0, count);
                        session.fsync(out);
                    }
                    Intent result = new Intent(activity, UpdateInstallReceiver.class)
                            .setAction(UpdateInstallReceiver.ACTION_INSTALL_RESULT);
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                    if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
                    PendingIntent status = PendingIntent.getBroadcast(activity, update.versionCode, result, flags);
                    session.commit(status.getIntentSender());
                } finally { apk.delete(); }
                MAIN.post(() -> callback.accept("Android is opening the update confirmation."));
            } catch (Exception failure) {
                if (sessionId >= 0) {
                    try { activity.getPackageManager().getPackageInstaller().abandonSession(sessionId); }
                    catch (Exception ignored) { }
                }
                String detail = failure.getMessage();
                MAIN.post(() -> callback.accept("Update failed: "
                        + failure.getClass().getSimpleName()
                        + (detail == null || detail.isEmpty() ? "" : " — " + detail)));
            }
        }, "mobile-update-install").start();
    }

    private static void download(UpdateInfo update, File destination) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(update.apkUrl).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(60000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("User-Agent", "PersonalLauncherMobile/7.0");
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new IllegalStateException("APK download HTTP " + code);
            int advertisedLength = connection.getContentLength();
            if (advertisedLength >= 0 && advertisedLength != update.apkSize) throw new IllegalStateException("APK size changed");
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long total = 0;
            byte[] block = new byte[32768];
            try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(destination)) {
                int count;
                while ((count = in.read(block)) != -1) {
                    total += count;
                    if (total > update.apkSize || total > MAX_APK_BYTES) throw new IllegalStateException("APK is too large");
                    digest.update(block, 0, count);
                    out.write(block, 0, count);
                }
                out.getFD().sync();
            }
            if (total != update.apkSize || !hex(digest.digest()).equals(update.sha256)) {
                destination.delete();
                throw new SecurityException("Release checksum did not match");
            }
        } finally { connection.disconnect(); }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) out.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return out.toString();
    }
}
