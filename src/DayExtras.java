package app.pixelcalender;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.widget.RemoteViews;
import java.io.*;
import java.net.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import org.json.*;

final class DayExtras {
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private static final String[] MOONS = {"\uD83C\uDF11","\uD83C\uDF12","\uD83C\uDF13","\uD83C\uDF14","\uD83C\uDF15","\uD83C\uDF16","\uD83C\uDF17","\uD83C\uDF18"};
    private static final String[] PHASES = {"New moon","Waxing crescent","First quarter","Waxing gibbous","Full moon","Waning gibbous","Last quarter","Waning crescent"};

    static int phase(LocalDate day) {
        double cycles = (ChronoUnit.DAYS.between(LocalDate.of(2000,1,6), day) + 0.25) / 29.530588853;
        return (int)Math.floor((cycles - Math.floor(cycles)) * 8 + 0.5) % 8;
    }

    static String moon(LocalDate day) { return MOONS[phase(day)]; }
    static String moonName(LocalDate day) { return PHASES[phase(day)]; }

    static String countdown(CalendarData data, LocalDate today) {
        String target = data.prefs.getString("countdownDate", "");
        if (target.isEmpty()) return "";
        long days = ChronoUnit.DAYS.between(today, LocalDate.parse(target));
        String name = data.prefs.getString("countdownTitle", "");
        if (days == 0) return name + " · " + UiWords.get(data.locale(), "Today");
        return days > 0 ? days + " days to " + name : name + " · " + (-days) + " days ago";
    }

    static String weather(CalendarData data, LocalDate day) {
        if (!data.prefs.getBoolean("weatherEnabled", false)) return "";
        try {
            JSONObject daily = new JSONObject(data.prefs.getString("weatherCache", "{}"));
            JSONArray values = daily.optJSONArray(day.toString());
            if (values == null || values.isNull(0) || values.isNull(1)) return "";
            int code = values.getInt(0);
            String icon = code == 0 ? "\u2600" : code < 45 ? "\u2601" : code < 51 ? "\u224b" :
                code >= 95 ? "\u26a1" : code >= 71 && code <= 77 || code >= 85 ? "\u2744" : "\u2614";
            return icon + " " + Math.round(values.getDouble(1)) + "\u00b0C";
        } catch (JSONException invalid) { return ""; }
    }

    interface Result { void complete(boolean success); }

    static void weatherRefresh(CalendarData data, String city, boolean force, Result done) {
        weatherRefresh(data, city, data.prefs.getString("weatherLatitude", ""), data.prefs.getString("weatherLongitude", ""), force, done);
    }

    static void weatherRefresh(CalendarData data, String city, String latitude, String longitude, boolean force, Result done) {
        if (city.isEmpty()) return;
        NETWORK.execute(() -> {
            long now = System.currentTimeMillis();
            if (!force && now - data.prefs.getLong("weatherAttempt", 0) < 3_600_000L) return;
            if (!force) data.prefs.edit().putLong("weatherAttempt", now).apply();
            try {
                String lat = latitude, lon = longitude;
                if (lat.isEmpty() || lon.isEmpty()) {
                    String query = java.net.URLEncoder.encode(city, "UTF-8");
                    JSONObject place = readJson("https://geocoding-api.open-meteo.com/v1/search?name=" + query + "&count=1").getJSONArray("results").getJSONObject(0);
                    lat = Double.toString(place.getDouble("latitude"));
                    lon = Double.toString(place.getDouble("longitude"));
                }
                JSONObject daily = readJson("https://api.open-meteo.com/v1/forecast?latitude=" + lat +
                    "&longitude=" + lon + "&daily=weather_code,temperature_2m_max&timezone=auto&forecast_days=14").getJSONObject("daily");
                JSONArray dates = daily.getJSONArray("time");
                JSONArray codes = daily.getJSONArray("weather_code");
                JSONArray highs = daily.getJSONArray("temperature_2m_max");
                JSONObject cache = new JSONObject();
                for (int i = 0; i < dates.length(); i++) cache.put(dates.getString(i), new JSONArray().put(codes.get(i)).put(highs.get(i)));
                if (force || (city.equals(data.prefs.getString("weatherCity", "")) && data.prefs.getBoolean("weatherEnabled", false))) {
                    data.prefs.edit().putString("weatherCity", city).putString("weatherLatitude", lat)
                        .putString("weatherLongitude", lon).putString("weatherCache", cache.toString())
                        .putLong("weatherAttempt", now).putLong("weatherUpdated", now).putBoolean("weatherEnabled", true).apply();
                }
                done.complete(true);
            } catch (Exception failure) { done.complete(false); }
        });
    }

    private static JSONObject readJson(String address) throws Exception {
        URLConnection connection = new URL(address).openConnection();
        connection.setConnectTimeout(7000);
        connection.setReadTimeout(7000);
        try (InputStream input = connection.getInputStream()) { return new JSONObject(CalendarFile.read(input)); }
    }

    static boolean savePhoto(Context context, Uri source) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try {
            try (InputStream input = context.getContentResolver().openInputStream(source)) { BitmapFactory.decodeStream(input, null, options); }
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 768) options.inSampleSize *= 2;
            Bitmap image;
            try (InputStream input = context.getContentResolver().openInputStream(source)) { image = BitmapFactory.decodeStream(input, null, options); }
            if (image == null) return false;
            android.util.AtomicFile file = new android.util.AtomicFile(photo(context));
            FileOutputStream output = file.startWrite();
            try {
                if (!image.compress(Bitmap.CompressFormat.JPEG, 88, output)) throw new IOException("Image encoding failed");
                file.finishWrite(output);
            } catch (IOException | RuntimeException failure) {
                file.failWrite(output);
                return false;
            } finally { image.recycle(); }
            return true;
        } catch (IOException | SecurityException error) { return false; }
    }

    static File photo(Context context) { return new File(context.getFilesDir(), "widget-photo.jpg"); }

    static void applyPhoto(Context context, RemoteViews views) {
        Bitmap bitmap = BitmapFactory.decodeFile(photo(context).getPath());
        views.setViewVisibility(R.id.widget_photo, bitmap == null ? android.view.View.GONE : android.view.View.VISIBLE);
        views.setImageViewBitmap(R.id.widget_photo, bitmap);
    }
}