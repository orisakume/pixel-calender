package app.pixelcalender;

import android.content.SharedPreferences;
import java.io.InputStream;
import java.net.URL;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class HolidayUpdates {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final long REFRESH_INTERVAL = 86_400_000L;

    static void refresh(CalendarData data, boolean force, Runnable finished) {
        Set<String> selected = new HashSet<>(data.prefs.getStringSet("holidayRegions", Collections.emptySet()));
        selected.add(data.code());
        selected.retainAll(Arrays.asList("GB", "HK"));
        if (selected.isEmpty()) { if (force) finished.run(); return; }
        WORKER.execute(() -> {
            boolean changed = false;
            SharedPreferences prefs = data.prefs;
            for (String code : selected) {
                long now = System.currentTimeMillis();
                if (!force && now - prefs.getLong("holidayAttempt." + code, 0) < REFRESH_INTERVAL) continue;
                prefs.edit().putLong("holidayAttempt." + code, now).apply();
                try {
                    String downloaded = download(code).toString();
                    if (!downloaded.equals(prefs.getString("holidayFeed." + code, ""))) {
                        prefs.edit().putString("holidayFeed." + code, downloaded).apply();
                        changed = true;
                    }
                } catch (Exception unavailable) {
                    // Keep downloaded and bundled holidays available offline.
                }
            }
            if (changed || force) finished.run();
        });
    }

    private static JSONArray download(String code) throws Exception {
        String address = code.equals("GB") ? "https://www.gov.uk/bank-holidays.json" : "https://www.1823.gov.hk/common/ical/en.ics";
        HttpsURLConnection connection = (HttpsURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(6000);
        String content;
        try (InputStream input = connection.getInputStream()) { content = CalendarFile.read(input); }
        finally { connection.disconnect(); }
        JSONArray days = new JSONArray();
        if (code.equals("GB")) {
            JSONArray records = new JSONObject(content).getJSONObject("england-and-wales").getJSONArray("events");
            for (int i = 0; i < records.length(); i++) {
                JSONObject record = records.getJSONObject(i);
                append(days, LocalDate.parse(record.getString("date")), record.getString("title"));
            }
        } else {
            for (CalendarData.Entry entry : CalendarFile.importEvents(content).entries) append(days, entry.day, entry.title);
        }
        if (days.length() == 0) throw new JSONException("Empty holiday feed");
        return days;
    }

    private static void append(JSONArray days, LocalDate day, String title) throws JSONException {
        if (day.getYear() >= 2028) days.put(new JSONArray().put(day.toString()).put(title));
    }

    static JSONArray cached(SharedPreferences prefs, String code) {
        try { return new JSONArray(prefs.getString("holidayFeed." + code, "[]")); }
        catch (JSONException invalid) { return new JSONArray(); }
    }
}