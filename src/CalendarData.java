package app.pixelcalender;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.json.*;

final class CalendarData {
    static final String[] REGIONS = {"India","Kerala, India","Tamil Nadu, India","Delhi, India","United States","United Kingdom (England & Wales)","Canada","Australia","Singapore","Japan","Maharashtra, India","Odisha, India","Assam, India","West Bengal, India","Hong Kong"};
    static final String[] CODES = {"IN","KL","TN","DL","US","GB","CA","AU","SG","JP","MH","OD","AS","WB","HK"};
    static final String[] LANGS = {"English","हिन्दी","മലയാളം","தமிழ்","Français","日本語"};
    static final String[] TAGS = {"en","hi","ml","ta","fr","ja"};
    static final int[] ALERT_MINUTES = {0, 10, 30, 60, 1440, 10080};
    static final int AT_TIME = 1;
    static final String[] REPEAT = {"None","Daily","Weekly","Monthly","Yearly"};
    final android.content.SharedPreferences prefs;
    final Context context;

    CalendarData(Context context) {
        this.context = context;
        prefs = context.getSharedPreferences("calendar", Context.MODE_PRIVATE);
    }

    Locale locale() { return Locale.forLanguageTag(prefs.getString("language", "en")); }
    String code() { return prefs.getString("region", "IN"); }
    String region() { return REGIONS[Arrays.asList(CODES).indexOf(code())]; }
    String time(LocalTime value) { return value.format(DateTimeFormatter.ofPattern("h:mm a", locale())); }

    static final class Entry {
        final String id, title, note;
        final LocalDate day;
        final LocalTime time;
        final int repeat;
        final boolean reminder, allDay, birthday;
        final int alerts;
        Entry(String id, String title, String note, LocalDate day, LocalTime time, int repeat, int alerts, boolean allDay, boolean birthday) {
            this.id = id;
            this.title = title;
            this.note = note;
            this.day = day;
            this.time = time;
            this.repeat = repeat;
            this.alerts = alerts;
            this.reminder = alerts != 0;
            this.birthday = birthday;
            this.allDay = allDay;
        }
        boolean occurs(LocalDate date) {
            if (date.isBefore(day)) return false;
            switch (repeat) {
                case 1: return true;
                case 2: return date.getDayOfWeek() == day.getDayOfWeek();
                case 3: return date.getDayOfMonth() == Math.min(day.getDayOfMonth(), date.lengthOfMonth());
                case 4: return date.getMonth() == day.getMonth() && date.getDayOfMonth() == Math.min(day.getDayOfMonth(), date.lengthOfMonth());
                default: return date.equals(day);
            }
        }
        long next(long after) {
            long next = Long.MAX_VALUE;
            for (int i = 0; i < ALERT_MINUTES.length; i++) {
                if ((alerts & (1 << i)) == 0) continue;
                LocalDate occurrence = nextOccurrence(after, ALERT_MINUTES[i]);
                if (occurrence != null) next = Math.min(next, alarmTime(occurrence, ALERT_MINUTES[i]));
            }
            return next == Long.MAX_VALUE ? -1 : next;
        }

        long alarmTime(LocalDate occurrence, int minutesBefore) {
            return occurrence.atTime(time).atZone(ZoneId.systemDefault()).minusMinutes(minutesBefore).toInstant().toEpochMilli();
        }

        LocalDate nextOccurrence(long after, int minutesBefore) {
            LocalDate first = Instant.ofEpochMilli(after).atZone(ZoneId.systemDefault()).toLocalDate();
            if (first.isBefore(day)) first = day;
            for (int offset = 0; offset <= 375; offset++) {
                LocalDate date = first.plusDays(offset);
                if (date.getYear() > 9999 || (repeat == 0 && date.isAfter(day))) return null;
                if (occurs(date) && alarmTime(date, minutesBefore) > after) return date;
            }
            return null;
        }
    }

    List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs.getString("entries", "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.getJSONObject(i);
                entries.add(new Entry(row.getString("id"), row.getString("title"), row.getString("note"),
                    LocalDate.parse(row.getString("day")), LocalTime.parse(row.getString("time")),
                    row.getInt("repeat"), row.optInt("alerts", row.optBoolean("reminder") ? AT_TIME : 0),
                    row.getBoolean("allDay"), row.optBoolean("birthday")));
            }
        } catch (JSONException ignored) { }
        return entries;
    }

    boolean change(Entry entry, boolean remove) {
        List<Entry> entries = entries();
        entries.removeIf(existing -> existing.id.equals(entry.id));
        if (!remove) entries.add(entry);
        JSONArray array = new JSONArray();
        for (Entry item : entries) {
            try {
                array.put(new JSONObject().put("id", item.id).put("title", item.title).put("note", item.note)
                    .put("day", item.day.toString()).put("time", item.time.toString()).put("repeat", item.repeat)
                    .put("alerts", item.alerts).put("allDay", item.allDay).put("birthday", item.birthday));
            } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        }
        if (!prefs.edit().putString("entries", array.toString()).commit()) return false;
        ReminderReceiver.cancel(context, entry);
        if (!remove) ReminderReceiver.schedule(context, entry);
        AgendaWidget.refresh(context);
        return true;
    }

    static final class Holiday {
        final String name, theme;
        Holiday(String name, String theme) { this.name = name; this.theme = theme; }
    }

    Map<LocalDate, List<Holiday>> holidays(int year) {
        Map<LocalDate, List<Holiday>> days = new HashMap<>();
        String region = code();
        try (BufferedReader input = new BufferedReader(new InputStreamReader(context.getAssets().open("holidays.txt"), java.nio.charset.StandardCharsets.UTF_8))) {
            String line;
            while ((line = input.readLine()) != null) {
                String[] row = line.split("\\|", -1);
                if (row.length != 4) continue;
                if (!row[0].equals(region) && !(row[0].equals("IN") && Arrays.asList("KL","TN","DL","MH","OD","AS","WB").contains(region))) continue;
                LocalDate day = row[1].length() == 5 ? MonthDay.parse("--" + row[1]).atYear(year) : LocalDate.parse(row[1]);
                if (day.getYear() == year) add(days, day, row[2], row[3]);
            }
        } catch (IOException ignored) { }
        LocalDate jan = LocalDate.of(year, 1, 1);
        if (region.equals("US")) {
            add(days, jan.plusMonths(10).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY)), "Thanksgiving", "harvest");
            add(days, jan.plusMonths(8).with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY)), "Labor Day", "");
            add(days, jan.plusMonths(4).with(TemporalAdjusters.lastInMonth(DayOfWeek.MONDAY)), "Memorial Day", "");
            add(days, jan.with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.MONDAY)), "Martin Luther King Jr. Day", "");
            add(days, jan.plusMonths(1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.MONDAY)), "Washington’s Birthday", "");
            add(days, jan.plusMonths(9).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.MONDAY)), "Columbus Day", "");
        }
        if (region.equals("CA")) {
            add(days, jan.plusMonths(9).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.MONDAY)), "Thanksgiving", "harvest");
            add(days, jan.plusMonths(8).with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY)), "Labour Day", "");
        }
        if (region.equals("GB")) {
            add(days, jan.plusMonths(4).with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY)), "Early May bank holiday", "");
            add(days, jan.plusMonths(4).with(TemporalAdjusters.lastInMonth(DayOfWeek.MONDAY)), "Spring bank holiday", "");
            add(days, jan.plusMonths(7).with(TemporalAdjusters.lastInMonth(DayOfWeek.MONDAY)), "Summer bank holiday", "");
        }
        return days;
    }

    private void add(Map<LocalDate,List<Holiday>> days, LocalDate date, String name, String theme) {
        days.computeIfAbsent(date, ignored -> new ArrayList<>()).add(new Holiday(name, theme));
    }

    boolean allowed(String permission) { return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED; }
    static final class LinkedItem {
        final String title;
        final LocalTime time;
        final boolean birthday;
        LinkedItem(String title, LocalTime time, boolean birthday) {
            this.title = title;
            this.time = time;
            this.birthday = birthday;
        }
    }

    Map<LocalDate, List<LinkedItem>> linked(LocalDate start, LocalDate end) {
        Map<LocalDate, List<LinkedItem>> result = new HashMap<>();
        if (prefs.getBoolean("contacts", false) && allowed(Manifest.permission.READ_CONTACTS)) {
            Uri uri = ContactsContract.Data.CONTENT_URI;
            try (Cursor cursor = context.getContentResolver().query(uri, new String[]{ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE},
                    ContactsContract.Data.MIMETYPE + "=? AND " + ContactsContract.CommonDataKinds.Event.TYPE + "=?",
                    new String[]{ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                        Integer.toString(ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY)}, null)) {
                if (cursor != null) while (cursor.moveToNext()) {
                    String raw = cursor.getString(1);
                    if (raw == null || raw.length() < 5) continue;
                    try {
                        MonthDay md = MonthDay.parse("--" + raw.substring(raw.length() - 5));
                        for (int year = start.getYear(); year <= end.getYear(); year++) {
                            LocalDate day = md.atYear(year);
                            if (!day.isBefore(start) && !day.isAfter(end)) {
                                List<LinkedItem> items = result.computeIfAbsent(day, ignored -> new ArrayList<>());
                                String title = cursor.getString(0);
                                if (title != null && items.stream().noneMatch(item -> item.birthday && title.equals(item.title))) items.add(new LinkedItem(title, null, true));
                            }
                        }
                    } catch (DateTimeException ignored) { }
                }
            } catch (RuntimeException ignored) { }
        }
        if (prefs.getBoolean("google", false) && allowed(Manifest.permission.READ_CALENDAR)) {
            ZoneId zone = ZoneId.systemDefault();
            Uri.Builder uri = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(uri, start.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli());
            ContentUris.appendId(uri, end.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli());
            try (Cursor cursor = context.getContentResolver().query(uri.build(),
                    new String[]{"title","begin","end","allDay"}, "account_type=? AND visible=1", new String[]{"com.google"}, "begin ASC")) {
                if (cursor != null) while (cursor.moveToNext()) {
                    boolean allDay = cursor.getInt(3) != 0;
                    ZoneId eventZone = allDay ? ZoneOffset.UTC : zone;
                    ZonedDateTime begin = Instant.ofEpochMilli(cursor.getLong(1)).atZone(eventZone);
                    LocalDate last = Instant.ofEpochMilli(Math.max(cursor.getLong(1), cursor.getLong(2) - 1)).atZone(eventZone).toLocalDate();
                    LocalDate day = begin.toLocalDate().isBefore(start) ? start : begin.toLocalDate();
                    for (; !day.isAfter(last) && !day.isAfter(end); day = day.plusDays(1)) {
                        LocalTime time = allDay || !day.equals(begin.toLocalDate()) ? null : begin.toLocalTime();
                        result.computeIfAbsent(day, ignored -> new ArrayList<>()).add(new LinkedItem(cursor.getString(0), time, false));
                    }
                }
            } catch (RuntimeException ignored) { }
        }
        return result;
    }
}