package com.sadique.launcher.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;

/** Bitmap artwork for the Android home-screen widget, based on the TV Harmony weather card. */
final class HarmonyWeatherArt {
    private static final int CLEAR = 1, PARTLY = 2, CLOUD = 3, FOG = 4,
            RAIN = 5, SNOW = 6, STORM = 7;
    private static final Object LOCK = new Object();
    private static int cachedCode = Integer.MIN_VALUE;
    private static boolean cachedDay;
    private static Bitmap cachedScene, cachedOrb, alternate;
    private static int phase = -1;
    private static final int[] MOONS = {R.drawable.nasa_moon0, R.drawable.nasa_moon1,
            R.drawable.nasa_moon2, R.drawable.nasa_moon3, R.drawable.nasa_moon4,
            R.drawable.nasa_moon5, R.drawable.nasa_moon6, R.drawable.nasa_moon7};
    private static Bitmap sun, moon, cloud, clouds, overcast, storm, fog;

    private HarmonyWeatherArt() { }

    static Bitmap scene(Context context, String json) {
        int code = json == null ? Integer.MIN_VALUE : Weather.code(json);
        boolean day = Weather.isDay(json);
        synchronized (LOCK) {
            prepare(context);
            if (cachedScene == null || cachedCode != code || cachedDay != day) render(code, day);
            return cachedScene;
        }
    }

    static Bitmap orb(Context context, String json) {
        scene(context, json);
        synchronized (LOCK) { return cachedOrb; }
    }

    static Bitmap alternate(Context context, String json) {
        synchronized (LOCK) {
            scene(context, json);
            return alternate;
        }
    }

    private static void render(int code, boolean day) {
        int kind = kind(code);
        cachedScene = drawScene(kind, day, code);
        cachedOrb = drawOrb(kind, day, code, 0);
        alternate = drawOrb(kind, day, code, 1);
        cachedCode = code;
        cachedDay = day;
    }

    private static void prepare(Context context) {
        int next = LunarPhase.index(System.currentTimeMillis());
        if (phase != next || moon == null) {
            moon = disc(decode(context, MOONS[next], 256), 55f);
            if (moon == null) moon = disc(decode(context, R.drawable.weather_moon_nasa, 256), 54f);
            phase = next;
            cachedScene = null;
        }
        if (sun != null) return;
        sun = disc(decode(context, R.drawable.nasa_sun, 256), 52f);
        clouds = decode(context, R.drawable.weather_clouds_noaa, 512);
        cloud = clouds == null ? null : extractCloud(clouds);
        overcast = decode(context, R.drawable.weather_overcast_noaa, 512);
        storm = decode(context, R.drawable.weather_storm_noaa, 512);
        fog = decode(context, R.drawable.weather_fog_noaa, 512);
    }

    private static Bitmap decode(Context context, int resource, int limit) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeResource(context.getResources(), resource, options);
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > limit) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeResource(context.getResources(), resource, options);
    }

    private static Bitmap disc(Bitmap source, float radius) {
        if (source == null) return null;
        Bitmap result = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader shader = new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix matrix = new Matrix();
        matrix.setScale(128f / source.getWidth(), 128f / source.getHeight());
        shader.setLocalMatrix(matrix);
        paint.setShader(shader);
        Canvas canvas = new Canvas(result);
        canvas.drawCircle(64, 64, radius, paint);
        return result;
    }

    private static Bitmap extractCloud(Bitmap source) {
        int width = 160, height = Math.max(1, Math.round(source.getHeight() * width / (float) source.getWidth()));
        Bitmap small = Bitmap.createScaledBitmap(source, width, height, true);
        int[] pixels = new int[width * height];
        small.getPixels(pixels, 0, width, 0, 0, width, height);
        if (small != source) small.recycle();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int at = y * width + x, pixel = pixels[at];
                float neutral = 1f - clamp((Color.blue(pixel) - Color.red(pixel) - 9) / 35f);
                float edge = Math.min(1f, Math.min(Math.min(x, width - 1 - x) / 12f,
                        Math.min(y, height - 1 - y) / 10f));
                if (y > height * .76f) edge *= Math.max(0f, (height * .94f - y) / (height * .18f));
                pixels[at] = (Math.round(255 * neutral * Math.max(0f, edge)) << 24) | (pixel & 0xffffff);
            }
        }
        Bitmap cutout = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        cutout.setPixels(pixels, 0, width, 0, 0, width, height);
        return cutout;
    }

    private static Bitmap drawScene(int kind, boolean day, int code) {
        // Keep both images sent through RemoteViews comfortably below Binder's
        // transaction limit. A 640x440 ARGB bitmap alone is over 1 MiB and can
        // make Vivo Home report "Couldn't add widget" when the user taps Add.
        Bitmap result = Bitmap.createBitmap(320, 220, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        int top = kind == 0 ? 0xff152131 : !day ? 0xff071529 : kind >= CLOUD ? 0xff294657 : 0xff206491;
        int bottom = kind == 0 ? 0xff07111f : !day ? 0xff14283a : kind >= CLOUD ? 0xff50646b : 0xff8eafb7;
        paint.setShader(new LinearGradient(0, 0, 0, 220, top, bottom, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, 320, 220, paint);
        paint.setShader(null);

        Bitmap photo = photo(kind);
        if (photo != null) {
            float scale = Math.max(320f / photo.getWidth(), 220f / photo.getHeight());
            float width = photo.getWidth() * scale, height = photo.getHeight() * scale;
            if (!day) paint.setColorFilter(new PorterDuffColorFilter(0xff53647c, PorterDuff.Mode.MULTIPLY));
            canvas.drawBitmap(photo, null, new RectF((320 - width) / 2, (220 - height) / 2,
                    (320 + width) / 2, (220 + height) / 2), paint);
            paint.setColorFilter(null);
        }

        paint.setShader(new LinearGradient(0, 0, 0, 220,
                new int[]{0x18030b17, 0x55030b17, 0xee030b17}, new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, 320, 220, paint);
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        if (kind == RAIN || kind == STORM) drawRain(canvas, paint, code);
        else if (kind == SNOW) drawSnow(canvas, paint, code);
        else if (kind == FOG) drawFog(canvas, paint);
        if (kind == STORM && (Math.abs(code) + (int) (System.currentTimeMillis() / 1_800_000L)) % 3 == 0) {
            paint.setColor(0x66f4f9ff);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            Path bolt = new Path();
            bolt.moveTo(222, 30); bolt.lineTo(207, 94); bolt.lineTo(225, 90);
            bolt.lineTo(210, 137); bolt.lineTo(244, 79); bolt.lineTo(225, 84); bolt.close();
            canvas.drawPath(bolt, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        return result;
    }

    private static Bitmap drawOrb(int kind, boolean day, int code, int frame) {
        Bitmap result = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.scale(.6f, .6f);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (kind == CLEAR || kind == PARTLY) {
            Bitmap disc = day ? sun : moon;
            paint.setColor(day ? 0x30ffb237 : 0x3092bdff);
            canvas.drawCircle(80, 78, 66 + 5 * frame, paint);
            paint.setColor(Color.WHITE);
            if (disc != null) canvas.drawBitmap(disc, null, new RectF(2, 0, 158, 156), paint);
        }
        if (kind != CLEAR && kind != 0) {
            if (cloud != null) {
                boolean wet = kind == RAIN || kind == STORM;
                paint.setColorFilter(new PorterDuffColorFilter(wet ? 0xff82909b : 0xffe3e8eb, PorterDuff.Mode.MULTIPLY));
                canvas.drawBitmap(cloud, null, new RectF(10 * frame, kind == PARTLY ? 57 : 24, 150 + 10 * frame, 156), paint);
                paint.setColorFilter(null);
            }
            if (kind == RAIN || kind == STORM) {
                paint.setColor(0xffa9c4d3);
                paint.setStrokeWidth(2f);
                int count = kind == STORM ? 8 : Math.max(4, Math.min(7, code % 8));
                for (int i = 0; i < count; i++) canvas.drawLine(35 + i * 15, 116 + frame * 10, 29 + i * 15, 138 + frame * 10, paint);
            } else if (kind == SNOW) {
                paint.setColor(0xfff0f5f7);
                for (int i = 0; i < 5; i++) canvas.drawCircle(34 + i * 19, 128 + frame * 10 + (i % 2) * 5, 2.4f, paint);
            } else if (kind == FOG) {
                paint.setColor(0xffd7e3e8);
                paint.setStrokeWidth(3f);
                for (int i = 0; i < 3; i++) canvas.drawLine(34, 119 + i * 9, 128 - i * 8, 119 + i * 9, paint);
            }
        }
        return result;
    }

    private static void drawRain(Canvas canvas, Paint paint, int code) {
        int count = kind(code) == STORM ? 36 : 23;
        long phase = System.currentTimeMillis() / 1_800_000L;
        paint.setStrokeWidth(.9f);
        for (int i = 0; i < count; i++) {
            float x = (i * 73 % 350) - 10;
            float y = (i * 47 + (phase % 20) * 7) % 248 - 20;
            paint.setAlpha(70 + (i % 5) * 16);
            canvas.drawLine(x, y, x - 3, y + 13, paint);
        }
        paint.setAlpha(255);
    }

    private static void drawSnow(Canvas canvas, Paint paint, int code) {
        long phase = System.currentTimeMillis() / 1_800_000L;
        paint.setColor(0xfff4f8fb);
        for (int i = 0; i < 24; i++) {
            float x = (i * 59) % 320 + (float) Math.sin(i * .7) * 5;
            float y = (i * 29 + (phase % 20) * (2 + i % 3)) % 230 - 10;
            canvas.drawCircle(x, y, .8f + (i % 3) * .35f, paint);
        }
    }

    private static void drawFog(Canvas canvas, Paint paint) {
        paint.setColor(0x99d8e2e6);
        paint.setStrokeWidth(2.4f);
        for (int i = 0; i < 5; i++) canvas.drawLine(26 + (i % 2) * 24, 122 + i * 15, 300 - (i % 3) * 20, 122 + i * 15, paint);
    }

    private static Bitmap photo(int kind) {
        switch (kind) {
            case PARTLY: return clouds;
            case CLOUD:
            case SNOW: return overcast;
            case FOG: return fog;
            case RAIN:
            case STORM: return storm;
            default: return null;
        }
    }

    private static int kind(int code) {
        switch (code) {
            case 0: case 1: return CLEAR;
            case 2: return PARTLY;
            case 3: return CLOUD;
            case 45: case 48: return FOG;
            case 51: case 53: case 55: case 56: case 57: case 61: case 63: case 65:
            case 66: case 67: case 80: case 81: case 82: return RAIN;
            case 71: case 73: case 75: case 77: case 85: case 86: return SNOW;
            case 95: case 96: case 99: return STORM;
            default: return 0;
        }
    }

    private static float clamp(float value) { return Math.max(0f, Math.min(1f, value)); }
}
