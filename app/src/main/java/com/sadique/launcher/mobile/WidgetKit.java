package com.sadique.launcher.mobile;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.widget.RemoteViews;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Date;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Shared code for the home-screen widget pack (10 widgets). Every widget
 * provider is a thin class that builds its own RemoteViews and uses this
 * helper for the date line, the tap actions, the cached weather and the
 * Open-Meteo fetch — the fetch logic lives here once, not once per widget.
 *
 * Weather reuses {@link Weather} (Open-Meteo, free, no key): the current
 * precise location once per refresh, Okara (30.81, 73.45) as the labelled
 * fallback, cached reading offline. A weather line is never blank: without
 * any reading it says "Weather unavailable" and each missing detail shows
 * "—". Coordinates go only to Open-Meteo for that one request and are
 * never stored, except the coarse ~2 km grid reference kept on the
 * device for the place-name cache (see {@link PlaceName}) — no
 * coordinates are ever uploaded or logged anywhere else. The place
 * name shown on the widgets ("54-2L", "Okara", ...) comes from a free
 * keyless reverse lookup (Nominatim / OpenStreetMap); when no name is
 * found the label stays "Current location".
 */
final class WidgetKit {
    static final int UPDATE_PERIOD_MILLIS = 1800000;
    static final String WEATHER_UNAVAILABLE = "Weather unavailable";
    static final String PREFS = "mobile_home";
    static final String WEATHER_KEY = "weather_text";
    static final String WEATHER_JSON_KEY = "weather_json";
    static final String WEATHER_LABEL_KEY = "weather_label";
    /** When the last weather fetch was attempted (millis); gates re-fetches. */
    static final String WEATHER_FETCHED_AT_KEY = "weather_fetched_at";
    /** The user's own Google Weather API key, typed in Launcher settings — phone only, never in the repo. */
    static final String GOOGLE_API_KEY_PREF = "google_weather_api_key";

    /** The user's Google Weather API key, or "" when none is set (Open-Meteo is used then). */
    static String googleApiKey(Context context) {
        String key = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(GOOGLE_API_KEY_PREF, "");
        return key == null ? "" : key;
    }

    /** Saves the Google Weather API key (trimmed; empty removes it). Phone only — never uploaded. */
    static void setGoogleApiKey(Context context, String key) {
        String trimmed = key == null ? "" : key.trim();
        android.content.SharedPreferences.Editor edit =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (trimmed.isEmpty()) edit.remove(GOOGLE_API_KEY_PREF);
        else edit.putString(GOOGLE_API_KEY_PREF, trimmed);
        edit.apply();
    }

    private WidgetKit() { }

    /** "EEEE, d MMMM" in the phone's locale, e.g. "Monday, 9 November". */
    static String dateLine() {
        return android.text.format.DateFormat.format("EEEE, d MMMM", new Date()).toString();
    }

    /** Fresh reading wins, else the cached reading, else "Weather unavailable" — never blank. */
    static String weatherText(String fresh, String cached) {
        if (fresh != null && !fresh.isEmpty()) return fresh;
        if (cached != null && !cached.isEmpty()) return cached;
        return WEATHER_UNAVAILABLE;
    }

    /** Last good weather line, from the shared cache (also written by HomeActivity). */
    static String cachedWeather(Context context) {
        String json = cachedJson(context);
        if (json != null) {
            String summary = Weather.summary(json, cachedLabel(context));
            if (summary != null) return summary;
        }
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(WEATHER_KEY, "");
    }

    /** Last good full weather JSON, or null. */
    static String cachedJson(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(WEATHER_JSON_KEY, null);
    }

    /** Label for the cached reading: the real place name ("54-2L"), "Current location", or "Okara · fallback". */
    static String cachedLabel(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(WEATHER_LABEL_KEY, "Okara · fallback");
    }

    /** When the last weather fetch was attempted, or 0 when never. */
    static long lastWeatherFetchAt(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(WEATHER_FETCHED_AT_KEY, 0);
    }

    /** Record a weather fetch attempt (success or not) so the next one waits out the interval. */
    static void noteWeatherFetchAttempt(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(WEATHER_FETCHED_AT_KEY, System.currentTimeMillis()).apply();
    }

    /** Tap a clock widget to open the app, where the location permission is first requested. */
    static PendingIntent tapToOpenApp(Context context, int requestCode) {
        Intent open = new Intent(context, HomeActivity.class);
        return PendingIntent.getActivity(context, requestCode, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Tap a weather widget to open the full Weather screen. */
    static PendingIntent tapToOpenWeather(Context context, int requestCode) {
        Intent open = new Intent(context, WeatherActivity.class);
        return PendingIntent.getActivity(context, requestCode, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** RemoteViews for a widget layout with the tap-to-open-app action already set. */
    static RemoteViews base(Context context, int layoutId, int widgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);
        views.setOnClickPendingIntent(R.id.widget_root, tapToOpenApp(context, widgetId));
        return views;
    }

    /** RemoteViews for a weather widget layout with the tap-to-open-Weather action already set. */
    static RemoteViews baseWeather(Context context, int layoutId, int widgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);
        views.setOnClickPendingIntent(R.id.widget_root, tapToOpenWeather(context, widgetId));
        return views;
    }

    /** Detail lines; a missing value shows "—" so the widget is never blank. */
    static String feelsLine(String json) {
        String v = json == null ? null : Weather.feelsLike(json);
        return "Feels like " + (v == null ? "—" : v);
    }

    static String windLine(String json) {
        String v = json == null ? null : Weather.wind(json);
        return "Wind " + (v == null ? "—" : v);
    }

    static String highLowLine(String json) {
        String v = json == null ? null : Weather.highLow(json);
        return v == null ? "High — · Low —" : v;
    }

    static String humidityLine(String json) {
        String v = json == null ? null : Weather.humidity(json);
        return "Humidity " + (v == null ? "—" : v);
    }

    static String rainLine(String json) {
        String v = json == null ? null : Weather.rainChance(json);
        return "Rain " + (v == null ? "—" : v);
    }

    static String uvLine(String json) {
        String v = json == null ? null : Weather.uvIndex(json);
        return "UV " + (v == null ? "—" : v);
    }

    static String pressureLine(String json) {
        String v = json == null ? null : Weather.pressure(json);
        return "Pressure " + (v == null ? "—" : v);
    }

    static String cloudLine(String json) {
        String v = json == null ? null : Weather.cloudCover(json);
        return "Cloud " + (v == null ? "—" : v);
    }

    /** Next sun event ("Sunset 5:20 PM"), or "Sunrise/Sunset —" with no data. */
    static String sunLine(String json) {
        Weather.SunEvent e = json == null ? null : Weather.sunEvent(json);
        return e == null ? "Sunrise/Sunset —" : e.label;
    }

    /** Sunrise or sunset icon for the next sun event (sunrise icon when unknown). */
    static int sunIcon(String json) {
        Weather.SunEvent e = json == null ? null : Weather.sunEvent(json);
        return e != null && !e.sunrise ? R.drawable.ic_sunset : R.drawable.ic_sunrise;
    }

    /** "H:26° L:18°" (iPhone style), or "H:— L:—" with no data. */
    static String highLowShortLine(String json) {
        String v = json == null ? null : Weather.highLowShort(json);
        return v == null ? "H:— L:—" : v;
    }

    /** Fill the sun row (icon + line) of a weather widget; never blank. */
    static void fillSun(Context context, RemoteViews views, String json) {
        views.setImageViewResource(R.id.widget_sun_icon, sunIcon(json));
        views.setTextViewText(R.id.widget_sun, sunLine(json));
    }

    /** Fill the Weather widget's lines from a fetch result, or the cache when there is none. */
    static void fillWeather(Context context, RemoteViews views, String json) {
        if (json == null) json = cachedJson(context);
        String temp = json == null ? null : Weather.temperature(json);
        String condition = json == null ? null : Weather.condition(json);
        views.setTextViewText(R.id.widget_temp, temp != null ? temp : "—");
        views.setTextViewText(R.id.widget_location, cachedLabel(context));
        views.setTextViewText(R.id.widget_condition, condition != null ? condition : WEATHER_UNAVAILABLE);
        fillHarmonyWeatherArt(context, views, json);
        views.setTextViewText(R.id.widget_highlow, highLowLine(json));
        views.setTextViewText(R.id.widget_feels, feelsLine(json));
        views.setTextViewText(R.id.widget_humidity, humidityLine(json));
        views.setTextViewText(R.id.widget_wind, windLine(json));
        views.setTextViewText(R.id.widget_rain, rainLine(json));
        fillSun(context, views, json);
    }

    /** Full-bleed sky photograph and sun/moon orb shared with the TV Harmony weather card. */
    static void fillHarmonyWeatherArt(Context context, RemoteViews views, String json) {
        views.setImageViewBitmap(R.id.widget_scene, HarmonyWeatherArt.scene(context, json));
        views.setImageViewBitmap(R.id.widget_orb, HarmonyWeatherArt.orb(context, json));
        views.setImageViewBitmap(R.id.widget_orb_alt, HarmonyWeatherArt.alternate(context, json));
    }

    /** Result of a weather fetch: the one-line summary, today's high/low, and the raw JSON. */

    /** One fresh GPS fix, waiting at most 8 seconds; null on timeout/failure.
     *  Runs on the fetch thread, never the UI thread. */
    @SuppressLint("MissingPermission")
    private static Location freshFix(LocationManager locations, String provider) {
        if (Build.VERSION.SDK_INT < 30) return null;
        try {
            if (!locations.isProviderEnabled(provider)) return null;
            AtomicReference<Location> fix = new AtomicReference<>();
            CountDownLatch done = new CountDownLatch(1);
            CancellationSignal cancel = new CancellationSignal();
            locations.getCurrentLocation(provider, cancel,
                    Runnable::run, location -> { fix.set(location); done.countDown(); });
            if (!done.await(8, TimeUnit.SECONDS)) cancel.cancel();
            return fix.get();
        } catch (Exception ignored) {
            return null;
        }
    }

    interface FetchCallback {
        void onResult(String summary, String highLow, String json);
    }

    /** Fetch the full detail feed on a background thread; the callback runs on that thread.
     *  Data source is Open-Meteo by default; when the user set a Google
     *  Weather API key in Launcher settings, Google is tried first and
     *  Open-Meteo is the fallback (see {@link Weather#fromGoogle}). */
    @SuppressLint("MissingPermission")
    static void fetchWeather(Context context, FetchCallback callback) {
        new Thread(() -> {
            String summary = null, highLow = null, json = null;
            double latitude = Weather.OKARA_LATITUDE, longitude = Weather.OKARA_LONGITUDE;
            String label = "Okara · fallback";
            try {
                if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        || context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    LocationManager locations = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
                    Location last = null;
                    if (locations != null) {
                        // Fresh GPS fix first when precise permission is held:
                        // last-known alone can be the old coarse network fix.
                        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                                == PackageManager.PERMISSION_GRANTED) {
                            last = freshFix(locations, LocationManager.GPS_PROVIDER);
                            if (last == null) last = freshFix(locations, LocationManager.NETWORK_PROVIDER);
                        }
                        if (last == null) {
                            try { last = locations.getLastKnownLocation(LocationManager.GPS_PROVIDER); }
                            catch (SecurityException ignored) { }
                        }
                        if (last == null) {
                            try { last = locations.getLastKnownLocation(LocationManager.NETWORK_PROVIDER); }
                            catch (SecurityException ignored) { }
                        }
                    }
                    if (last != null) {
                        latitude = last.getLatitude(); longitude = last.getLongitude(); label = "Current location";
                        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                                .putString("weather_lat", Double.toString(Math.round(latitude * 1000.0) / 1000.0))
                                .putString("weather_lon", Double.toString(Math.round(longitude * 1000.0) / 1000.0)).apply();
                    } else {
                        // No fix this time (indoors, GPS slow): reuse the
                        // last good place instead of jumping to Okara.
                        android.content.SharedPreferences prefs =
                                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                        try {
                            latitude = Double.parseDouble(prefs.getString("weather_lat", ""));
                            longitude = Double.parseDouble(prefs.getString("weather_lon", ""));
                            label = "Current location";
                        } catch (Exception noSavedPlace) { /* Okara fallback stays */ }
                    }
                }
                // Real place name for the weather panel ("54-2L", "Okara", ...):
                // one free keyless reverse lookup, cached — see PlaceName.
                // No name found (or no network) keeps "Current location".
                if ("Current location".equals(label)) {
                    String place = PlaceName.resolve(context, latitude, longitude);
                    if (place != null && !place.isEmpty()) label = place;
                }
                // Google Weather API when the user set a key in Launcher
                // settings (3 calls a refresh: current + hourly + daily);
                // any failure falls through to Open-Meteo below, so the
                // widget never goes blank because of a bad key or quota.
                String key = googleApiKey(context);
                if (key != null && !key.isEmpty()) {
                    json = fetchGoogleJson(latitude, longitude, key);
                    if (json != null) {
                        summary = Weather.summary(json, label);
                        highLow = Weather.highLow(json);
                    } else {
                        // Say why Google failed instead of silently using
                        // Open-Meteo (e.g. BILLING_DISABLED on a key whose
                        // project has no billing account attached).
                        String reason = lastGoogleError;
                        label = label + " · Open-Meteo (Google: "
                                + (reason == null || reason.isEmpty() ? "failed" : reason) + ")";
                    }
                }
                if (json == null) {
                    HttpURLConnection connection = (HttpURLConnection) new URL(Weather.detailUrl(latitude, longitude)).openConnection();
                    connection.setConnectTimeout(5000); connection.setReadTimeout(5000); connection.setRequestMethod("GET");
                    if (connection.getResponseCode() == 200) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] block = new byte[4096]; int length;
                        try (InputStream in = connection.getInputStream()) {
                            while ((length = in.read(block)) != -1) { if (out.size() + length > 65536) break; out.write(block, 0, length); }
                        }
                        json = out.toString("UTF-8");
                        summary = Weather.summary(json, label);
                        highLow = Weather.highLow(json);
                    }
                    connection.disconnect();
                }
            } catch (Exception offline) { /* Cached readings stay; the line never goes blank. */ }
            if (summary != null) {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putString(WEATHER_KEY, summary).putString(WEATHER_JSON_KEY, json).putString(WEATHER_LABEL_KEY, label).apply();
            }
            callback.onResult(summary, highLow, json);
        }).start();
    }

    /**
     * Google Weather API fetch: current conditions + 48 hourly + 7 daily,
     * mapped into the Open-Meteo JSON shape by {@link Weather#fromGoogle}.
     * Returns null on any failure (bad key, quota spent, offline) — the
     * caller then falls back to Open-Meteo. Runs on the caller's thread.
     */
    private static volatile String lastGoogleError;

    private static String fetchGoogleJson(double latitude, double longitude, String key) {
        lastGoogleError = null;
        try {
            String current = get(Weather.googleCurrentConditionsUrl(latitude, longitude, key));
            if (current == null) return null;
            String hours = get(Weather.googleForecastHoursUrl(latitude, longitude, key));
            String days = get(Weather.googleForecastDaysUrl(latitude, longitude, key));
            String mapped = Weather.fromGoogle(current, hours, days);
            if (mapped == null && lastGoogleError == null) lastGoogleError = "bad response";
            return mapped;
        } catch (Exception offline) { return null; }
    }

    /** One HTTP GET, response body as UTF-8 (capped at 256 KB), or null on any failure. */
    private static String get(String url) {
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestMethod("GET");
            int code = connection.getResponseCode();
            if (code != 200) {
                lastGoogleError = "HTTP " + code + errorReason(connection);
                connection.disconnect();
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] block = new byte[4096];
            int length;
            try (InputStream in = connection.getInputStream()) {
                while ((length = in.read(block)) != -1) {
                    if (out.size() + length > 262144) break;
                    out.write(block, 0, length);
                }
            }
            connection.disconnect();
            return out.toString("UTF-8");
        } catch (Exception offline) {
            if (lastGoogleError == null) lastGoogleError = offline.getClass().getSimpleName();
            return null;
        }
    }

    /** Google error reason (e.g. BILLING_DISABLED) from an error body, or "". */
    private static String errorReason(HttpURLConnection connection) {
        try (InputStream in = connection.getErrorStream()) {
            if (in == null) return "";
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] block = new byte[4096];
            int length;
            while ((length = in.read(block)) != -1) {
                if (out.size() + length > 16384) break;
                out.write(block, 0, length);
            }
            String body = out.toString("UTF-8");
            for (String field : new String[]{"\"reason\"", "\"status\""}) {
                int start = body.indexOf(field);
                if (start >= 0) {
                    start = body.indexOf('"', start + field.length() + 1);
                    if (start >= 0) {
                        int end = body.indexOf('"', start + 1);
                        if (end > start + 1) return " " + body.substring(start + 1, end);
                    }
                }
            }
        } catch (Exception ignored) { }
        return "";
    }

    /** Refresh every installed widget of the pack (called when the app resumes, e.g. after granting location). */
    static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        AnalogClockWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, AnalogClockWidget.class)));
        AnalogClockDarkWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, AnalogClockDarkWidget.class)));
        AnalogClockWeatherWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, AnalogClockWeatherWidget.class)));
        DigitalClockWeatherWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, DigitalClockWeatherWidget.class)));
        DigitalClockWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, DigitalClockWidget.class)));
        WeatherWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, WeatherWidget.class)));
        AnalogClockDateWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, AnalogClockDateWidget.class)));
        BigClockWeatherWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, BigClockWeatherWidget.class)));
        MechanicalClockWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, MechanicalClockWidget.class)));
        ClockWeatherWidget.update(context, manager, manager.getAppWidgetIds(new ComponentName(context, ClockWeatherWidget.class)));
    }

    /** Cancels any clock alarm left by an older installed build. */
    static void cancelWidgetTick(Context context, Class<?> receiver, String action, int requestCode) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        Intent tick = new Intent(context, receiver).setAction(action);
        PendingIntent pending = PendingIntent.getBroadcast(context, requestCode, tick,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending != null) {
            alarms.cancel(pending);
            pending.cancel();
        }
    }
}
