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
    static final String[] REGIONS = {"India","Andhra Pradesh, India","Kerala, India","Tamil Nadu, India","Delhi, India","United States","United Kingdom (England & Wales)","Canada","Australia","Singapore","Japan","Maharashtra, India","Odisha, India","Assam, India","West Bengal, India","Hong Kong","Telangana, India","Karnataka, India","Germany","Spain","France"};
    static final String[] CODES = {"IN","AP","KL","TN","DL","US","GB","CA","AU","SG","JP","MH","OD","AS","WB","HK","TG","KA","DE","ES","FR"};
    static final String[] LANGS = {"English","हिन्दी","മലയാളം","தமிழ்","Français","日本語","Deutsch","Español"};
    static final String[] TAGS = {"en","hi","ml","ta","fr","ja","de","es"};
    static final int[] ALERT_MINUTES = {0, 10, 30, 60, 1440, 10080};
    static final int AT_TIME = 1;
    static final String[] REPEAT = {"None","Daily","Weekly","Monthly","Yearly","Weekdays","Every other week"};
    static final String[] CALENDARS = {"Personal", "Work", "Family"};
    static final int[] CALENDAR_COLORS = {0xffa6c3ff, 0xff7de0cb, 0xffffbcda};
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
        final int alerts, calendar;
        final long duration;
        final String location, link, zoneId;
        final LocalDate until;
        final Set<LocalDate> skipped;
        Entry(String id, String title, String note, LocalDate day, LocalTime time, int repeat, int alerts, boolean allDay, boolean birthday) {
            this(id, title, note, day, time, repeat, alerts, allDay, birthday,
                allDay ? 1440 : 0, "", "", 0, null, Collections.emptySet());
        }

        Entry(String id, String title, String note, LocalDate day, LocalTime time, int repeat, int alerts,
              boolean allDay, boolean birthday, long duration, String location, String link,
              int calendar, LocalDate until, Set<LocalDate> skipped) {
            this(id, title, note, day, time, repeat, alerts, allDay, birthday, duration, location, link, calendar, until, skipped, "");
        }

        Entry(String id, String title, String note, LocalDate day, LocalTime time, int repeat, int alerts,
              boolean allDay, boolean birthday, long duration, String location, String link,
              int calendar, LocalDate until, Set<LocalDate> skipped, String zoneId) {
            this.zoneId = allDay ? "" : zoneId;
            this.duration = duration;
            this.location = location;
            this.link = link;
            this.calendar = calendar;
            this.until = until;
            this.skipped = new HashSet<>(skipped);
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
            if (date.isBefore(day) || (until != null && date.isAfter(until)) || skipped.contains(date)) return false;
            switch (repeat) {
                case 1: return true;
                case 2: return date.getDayOfWeek() == day.getDayOfWeek();
                case 3: return date.getDayOfMonth() == Math.min(day.getDayOfMonth(), date.lengthOfMonth());
                case 4: return date.getMonth() == day.getMonth() && date.getDayOfMonth() == Math.min(day.getDayOfMonth(), date.lengthOfMonth());
                case 5: return date.getDayOfWeek().getValue() <= 5;
                case 6: return java.time.temporal.ChronoUnit.DAYS.between(day, date) % 14 == 0;
                default: return date.equals(day);
            }
        }
        LocalDateTime start(LocalDate occurrence) {
            return occurrence.atTime(allDay ? LocalTime.MIDNIGHT : time);
        }

        ZoneId zone() {
            return zoneId.isEmpty() ? ZoneId.systemDefault() : ZoneId.of(zoneId);
        }

        LocalDateTime displayStart(LocalDate occurrence) {
            if (zoneId.isEmpty()) return start(occurrence);
            return start(occurrence).atZone(zone()).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        }

        LocalDateTime displayEnd(LocalDate occurrence) {
            LocalDateTime end = start(occurrence).plusMinutes(duration);
            if (zoneId.isEmpty()) return end;
            return end.atZone(zone()).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        }

        List<LocalDate> occurrencesOn(LocalDate date) {
            List<LocalDate> matches = new ArrayList<>();
            long margin = zoneId.isEmpty() ? 0 : 2;
            LocalDate first = date.minusDays((duration + 1439) / 1440 + margin);
            if (first.isBefore(day)) first = day;
            LocalDate last = date.plusDays(margin);
            for (LocalDate candidate = first; !candidate.isAfter(last); candidate = candidate.plusDays(1)) {
                if (!occurs(candidate)) continue;
                LocalDateTime start = displayStart(candidate);
                if (!start.toLocalDate().isAfter(date) &&
                    (start.toLocalDate().equals(date) || displayEnd(candidate).isAfter(date.atStartOfDay()))) matches.add(candidate);
            }
            return matches;
        }

        boolean covers(LocalDate date) {
            if (zoneId.isEmpty() && duration <= (allDay ? 1440 : 0)) return occurs(date);
            return !occurrencesOn(date).isEmpty();
        }

        Entry duplicate(LocalDate startDay) {
            return new Entry(UUID.randomUUID().toString(), title, note, startDay, time, 0, alerts, allDay, false,
                duration, location, link, calendar, null, Collections.emptySet(), zoneId);
        }

        Entry range(LocalDate end, Set<LocalDate> exceptions) {
            return new Entry(id, title, note, day, time, repeat, alerts, allDay, birthday,
                duration, location, link, calendar, end, exceptions, zoneId);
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
            return occurrence.atTime(time).atZone(zone()).minusMinutes(minutesBefore).toInstant().toEpochMilli();
        }

        LocalDate nextOccurrence(long after, int minutesBefore) {
            LocalDate first = Instant.ofEpochMilli(after).atZone(zone()).toLocalDate();
            if (first.isBefore(day)) first = day;
            for (int offset = 0; offset <= 740; offset++) {
                LocalDate date = first.plusDays(offset);
                if (date.getYear() > 9999 || (repeat == 0 && date.isAfter(day)) || (until != null && date.isAfter(until))) return null;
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
                entries.add(decode(row));
            }
        } catch (JSONException ignored) { }
        return entries;
    }

    static Entry decode(JSONObject row) throws JSONException {
        boolean allDay = row.getBoolean("allDay");
        Set<LocalDate> skipped = new HashSet<>();
        JSONArray dates = row.optJSONArray("skipped");
        if (dates != null) for (int i = 0; i < dates.length(); i++) skipped.add(LocalDate.parse(dates.getString(i)));
        String until = row.optString("until");
        return new Entry(row.getString("id"), row.getString("title"), row.getString("note"),
            LocalDate.parse(row.getString("day")), LocalTime.parse(row.getString("time")),
            row.getInt("repeat"), row.optInt("alerts", row.optBoolean("reminder") ? AT_TIME : 0),
            allDay, row.optBoolean("birthday"), Math.max(0, Math.min(527040, row.optLong("duration", allDay ? 1440 : 0))),
            row.optString("location"), row.optString("link"), Math.max(0, Math.min(CALENDARS.length - 1, row.optInt("calendar"))),
            until.isEmpty() ? null : LocalDate.parse(until), skipped, validZone(row.optString("zone")));
    }

    private static String validZone(String zone) {
        if (zone.isEmpty()) return zone;
        try { return ZoneId.of(zone).getId(); } catch (DateTimeException invalid) { return ""; }
    }

    static JSONObject encode(Entry entry) throws JSONException {
        JSONArray skipped = new JSONArray();
        for (LocalDate date : entry.skipped) skipped.put(date.toString());
        return new JSONObject().put("id", entry.id).put("title", entry.title).put("note", entry.note)
            .put("day", entry.day.toString()).put("time", entry.time.toString()).put("repeat", entry.repeat)
            .put("alerts", entry.alerts).put("allDay", entry.allDay).put("birthday", entry.birthday)
            .put("zone", entry.zoneId).put("duration", entry.duration).put("location", entry.location).put("link", entry.link)
            .put("calendar", entry.calendar).put("until", entry.until == null ? "" : entry.until.toString()).put("skipped", skipped);
    }

    int visibleMask() { return prefs.getInt("calendarMask", 7); }
    boolean visible(Entry entry) { return (visibleMask() & (1 << entry.calendar)) != 0 && (!entry.birthday || shown("Birthdays")); }

    boolean shown(String key) { return prefs.getBoolean("show." + key, !key.equals("Moon phases")); }

    boolean change(Entry entry, boolean remove) {
        return change(remove ? Collections.emptyList() : Collections.singletonList(entry), Collections.singleton(entry.id));
    }

    boolean change(List<Entry> replacements, Set<String> removed) {
        List<Entry> previous = entries();
        Map<String, Entry> next = new LinkedHashMap<>();
        for (Entry entry : previous) if (!removed.contains(entry.id)) next.put(entry.id, entry);
        for (Entry entry : replacements) next.put(entry.id, entry);
        if (!write(next.values(), prefs.edit())) return false;
        Set<String> changed = new HashSet<>(removed);
        for (Entry entry : replacements) changed.add(entry.id);
        for (Entry entry : previous) if (changed.contains(entry.id)) ReminderReceiver.cancel(context, entry);
        for (Entry entry : replacements) ReminderReceiver.schedule(context, entry);
        AgendaWidget.refresh(context);
        return true;
    }

    boolean write(Collection<Entry> entries, SharedPreferences.Editor settings) {
        JSONArray array = new JSONArray();
        try {
            for (Entry entry : entries) array.put(encode(entry));
        } catch (JSONException failure) { return false; }
        return settings.putString("entries", array.toString()).commit();
    }

    static final class Holiday {
        final String name, theme;
        boolean festival() {
            if (theme.equals("india")) return false;
            if (theme.equals("winter")) return name.toLowerCase(Locale.ROOT).contains("christmas") || !name.equals("Boxing Day");
            if (theme.equals("harvest") && name.equals("Thanksgiving")) return true;
            return !theme.isEmpty() || name.matches("(?i).*(Eid|Puja|Festival|Carnival|Easter|Jayanti|Vrata|Vavu).*");
        }
        Holiday(String name, String theme) { this.name = name; this.theme = theme; }
    }

    Map<LocalDate, List<Holiday>> holidays(int year) {
        return holidays(year, code());
    }

    Map<LocalDate, List<Holiday>> displayedHolidays(int year) {
        Map<LocalDate, List<Holiday>> days = holidays(year);
        for (String region : prefs.getStringSet("holidayRegions", Collections.emptySet())) {
            if (region.equals(code()) || !Arrays.asList(CODES).contains(region)) continue;
            holidays(year, region).forEach((day, list) -> {
                for (Holiday holiday : list) add(days, day, holiday.name, holiday.theme);
            });
        }
        for (List<Holiday> list : days.values()) list.removeIf(holiday -> !shown(holiday.festival() ? "Festivals" : "Public holidays"));
        days.values().removeIf(List::isEmpty);
        return days;
    }

    private Map<LocalDate, List<Holiday>> holidays(int year, String region) {
        Map<LocalDate, List<Holiday>> days = new HashMap<>();
        try (BufferedReader input = new BufferedReader(new InputStreamReader(context.getAssets().open("holidays.txt"), java.nio.charset.StandardCharsets.UTF_8))) {
            String line;
            while ((line = input.readLine()) != null) {
                String[] row = line.split("\\|", -1);
                if (row.length != 4) continue;
                if (!row[0].equals(region) && !(row[0].equals("IN") && Arrays.asList("KL","TN","DL","MH","OD","AS","WB","TG","KA","AP").contains(region))) continue;
                LocalDate day = row[1].length() == 5 ? MonthDay.parse("--" + row[1]).atYear(year) : LocalDate.parse(row[1]);
                if (day.getYear() != year) continue;
                if (row[0].equals("AP") || row[0].equals("TG") || row[0].equals("KA")) {
                    String inheritedName = row[2];
                    if (inheritedName.equals("Vinayaka Chavithi")) inheritedName = "Ganesh Chaturthi";
                    if (inheritedName.equals("Sri Krishna Ashtami")) inheritedName = "Janmashtami";
                    if (inheritedName.equals("Vijaya Dasami")) inheritedName = "Dussehra";
                    String replaced = inheritedName;
                    for (List<Holiday> list : days.values()) list.removeIf(item -> item.name.equals(replaced));
                    days.values().removeIf(List::isEmpty);
                }
                add(days, day, row[2], row[3]);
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
        if (year >= 1583 && Arrays.asList("DE", "FR", "ES").contains(region)) {
            LocalDate easter = easterSunday(year);
            add(days, easter, "Easter Sunday", "winter");
            if (!region.equals("FR")) add(days, easter.minusDays(2), "Good Friday", "");
            if (!region.equals("ES")) {
                add(days, easter.plusDays(1), "Easter Monday", "");
                add(days, easter.plusDays(39), "Ascension Day", "");
                add(days, easter.plusDays(50), "Whit Monday", "");
            }
        }

        JSONArray cached = HolidayUpdates.cached(prefs, region);
        for (int i = 0; i < cached.length(); i++) {
            JSONArray holiday = cached.optJSONArray(i);
            if (holiday == null) continue;
            LocalDate day = LocalDate.parse(holiday.optString(0));
            if (day.getYear() != year) continue;
            String name = holiday.optString(1);
            String theme = name.toLowerCase(Locale.ROOT).contains("lunar new year") ? "lunar"
                : name.toLowerCase(Locale.ROOT).contains("christmas") ? "winter" : "";
            if (!days.containsKey(day)) add(days, day, name, theme);
        }
        return days;
    }

    private static LocalDate easterSunday(int year) {
        int cycle = year % 19;
        int century = year / 100;
        int remainder = year % 100;
        int lunar = (19 * cycle + century - century / 4 - (century - (century + 8) / 25 + 1) / 3 + 15) % 30;
        int weekday = (32 + 2 * (century % 4) + 2 * (remainder / 4) - lunar - remainder % 4) % 7;
        int correction = (cycle + 11 * lunar + 22 * weekday) / 451;
        int date = lunar + weekday - 7 * correction + 114;
        return LocalDate.of(year, date / 31, date % 31 + 1);
    }

    private void add(Map<LocalDate,List<Holiday>> days, LocalDate date, String name, String theme) {
        List<Holiday> items = days.computeIfAbsent(date, ignored -> new ArrayList<>());
        if (items.stream().noneMatch(item -> item.name.equals(name))) items.add(new Holiday(name, theme));
    }

    boolean allowed(String permission) { return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED; }
    static final class LinkedItem {
        final String title;
        final LocalTime time;
        final boolean birthday;
        final long eventId;
        final String source;
        final LocalDateTime begin, end;
        final boolean allDay;
        LinkedItem(String title, LocalTime time, boolean birthday) {
            this(title, time, birthday, -1);
        }

        LinkedItem(String title, LocalTime time, boolean birthday, long eventId) {
            this(title, time, birthday, eventId, "", null, null, time == null);
        }
        LinkedItem(String title, LocalTime time, boolean birthday, long eventId, String source,
                   LocalDateTime begin, LocalDateTime end, boolean allDay) {
            this.source = source == null ? "" : source;
            this.begin = begin;
            this.end = end;
            this.allDay = allDay;
            this.eventId = eventId;
            this.title = title;
            this.time = time;
            this.birthday = birthday;
        }
    }

    Map<LocalDate, List<LinkedItem>> linked(LocalDate start, LocalDate end) {
        Map<LocalDate, List<LinkedItem>> result = new HashMap<>();
        if (shown("Birthdays") && prefs.getBoolean("contacts", false) && allowed(Manifest.permission.READ_CONTACTS)) {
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
                    new String[]{"title","begin","end","allDay","event_id",CalendarContract.Calendars.CALENDAR_DISPLAY_NAME}, "account_type=? AND visible=1", new String[]{"com.google"}, "begin ASC")) {
                if (cursor != null) while (cursor.moveToNext()) {
                    boolean allDay = cursor.getInt(3) != 0;
                    ZoneId eventZone = allDay ? ZoneOffset.UTC : zone;
                    ZonedDateTime begin = Instant.ofEpochMilli(cursor.getLong(1)).atZone(eventZone);
                    LocalDate last = Instant.ofEpochMilli(Math.max(cursor.getLong(1), cursor.getLong(2) - 1)).atZone(eventZone).toLocalDate();
                    LocalDate day = begin.toLocalDate().isBefore(start) ? start : begin.toLocalDate();
                    for (; !day.isAfter(last) && !day.isAfter(end); day = day.plusDays(1)) {
                        LocalTime time = allDay || !day.equals(begin.toLocalDate()) ? null : begin.toLocalTime();
                        result.computeIfAbsent(day, ignored -> new ArrayList<>()).add(new LinkedItem(cursor.getString(0), time, false, cursor.getLong(4),
                            cursor.getString(5), begin.toLocalDateTime(),
                            Instant.ofEpochMilli(cursor.getLong(2)).atZone(eventZone).toLocalDateTime(), allDay));
                    }
                }
            } catch (RuntimeException ignored) { }
        }

        return result;
    }
}