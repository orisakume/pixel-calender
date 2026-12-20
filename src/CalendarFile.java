package app.pixelcalender;

import android.content.SharedPreferences;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.json.*;

final class CalendarFile {
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss", Locale.ROOT);
    private static final String[] SETTINGS = {"region", "language", "calendarMask", "holidayRegions", "contacts", "google", "show.Birthdays", "show.Public holidays", "show.Festivals", "show.Moon phases"};
    private static final String[] FREQUENCY = {"", "DAILY", "WEEKLY", "MONTHLY", "YEARLY"};

    static byte[] backup(CalendarData data) throws JSONException {
        JSONArray entries = new JSONArray();
        for (CalendarData.Entry entry : data.entries()) entries.put(CalendarData.encode(entry));
        JSONObject settings = new JSONObject();
        for (String key : SETTINGS) {
            Object value = data.prefs.getAll().get(key);
            if (value instanceof Set) settings.put(key, new JSONArray((Set<?>) value));
            else if (value != null) settings.put(key, value);
        }
        return new JSONObject().put("format", "Pixel Calender").put("version", 1)
            .put("entries", entries).put("settings", settings).put("tasks", new Organizer(data).rows("tasks"))
            .put("templates", new Organizer(data).rows("templates")).toString(2).getBytes(StandardCharsets.UTF_8);
    }

    static boolean restore(CalendarData data, String text) throws JSONException {
        JSONObject root = new JSONObject(text);
        if (!"Pixel Calender".equals(root.getString("format")) || root.getInt("version") != 1) throw new JSONException("Unsupported backup");
        JSONArray events = root.getJSONArray("entries");
        JSONObject settings = root.getJSONObject("settings");
        List<CalendarData.Entry> entries = new ArrayList<>();
        for (int i = 0; i < events.length(); i++) {
            CalendarData.Entry entry = CalendarData.decode(events.getJSONObject(i));
            if (entry.day.getYear() < 1 || entry.day.getYear() > 9999 ||
                entry.repeat < 0 || entry.repeat >= CalendarData.REPEAT.length) throw new JSONException("Invalid event");
            entries.add(entry);
        }

        SharedPreferences.Editor editor = data.prefs.edit();
        String region = settings.optString("region", "IN");
        String language = settings.optString("language", "en");
        if (Arrays.asList(CalendarData.CODES).contains(region)) editor.putString("region", region);
        if (Arrays.asList(CalendarData.TAGS).contains(language)) editor.putString("language", language);
        editor.putInt("calendarMask", settings.optInt("calendarMask", 7) & 7);
        editor.putBoolean("contacts", settings.optBoolean("contacts"));
        editor.putBoolean("google", settings.optBoolean("google"));
        Set<String> regions = new HashSet<>();
        JSONArray choices = settings.optJSONArray("holidayRegions");
        if (choices != null) for (int i = 0; i < choices.length(); i++) {
            if (Arrays.asList(CalendarData.CODES).contains(choices.optString(i))) regions.add(choices.optString(i));
        }
        editor.putStringSet("holidayRegions", regions);
        for (String key : new String[]{"tasks", "templates"}) {
            JSONArray rows = root.optJSONArray(key);
            if (rows != null) editor.putString(key, rows.toString());
        }
        for (String key : new String[]{"show.Birthdays", "show.Public holidays", "show.Festivals", "show.Moon phases"})
            if (settings.has(key)) editor.putBoolean(key, settings.optBoolean(key));
        List<CalendarData.Entry> previous = data.entries();
        if (!data.write(entries, editor)) return false;
        for (CalendarData.Entry entry : previous) ReminderReceiver.cancel(data.context, entry);
        for (CalendarData.Entry entry : entries) ReminderReceiver.schedule(data.context, entry);
        AgendaWidget.refresh(data.context);
        return true;
    }

    static String read(InputStream input) throws IOException {
        if (input == null) throw new IOException("Missing input");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (bytes.size() + count > 5_000_000) throw new IOException("The file exceeds 5 MB");
            bytes.write(buffer, 0, count);
        }
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }

    static byte[] exportEvents(List<CalendarData.Entry> entries) {
        StringBuilder out = new StringBuilder();
        for (String line : new String[]{"BEGIN:VCALENDAR","VERSION:2.0","PRODID:-//Pixel Calender//Calendar//EN","CALSCALE:GREGORIAN"}) line(out, line);
        for (CalendarData.Entry entry : entries) {
            line(out, "BEGIN:VEVENT");
            line(out, "UID:" + escape(entry.id));
            line(out, "DTSTAMP:" + TIME.format(LocalDateTime.now(ZoneOffset.UTC)) + "Z");
            line(out, "SUMMARY:" + escape(entry.title));
            if (!entry.note.isEmpty()) line(out, "DESCRIPTION:" + escape(entry.note));
            if (!entry.location.isEmpty()) line(out, "LOCATION:" + escape(entry.location));
            if (!entry.link.isEmpty()) line(out, "URL:" + escape(entry.link));
            line(out, property("DTSTART", entry.start(entry.day), entry));
            if (entry.duration > 0) line(out, property("DTEND", entry.start(entry.day).plusMinutes(entry.duration), entry));
            String rule = rule(entry);
            if (!rule.isEmpty()) line(out, "RRULE:" + rule);
            for (LocalDate date : entry.skipped) line(out, property("EXDATE", entry.start(date), entry));
            for (int i = 0; i < CalendarData.ALERT_MINUTES.length; i++) {
                if ((entry.alerts & (1 << i)) == 0) continue;
                line(out, "BEGIN:VALARM");
                long minutes = CalendarData.ALERT_MINUTES[i] - (entry.allDay ? entry.time.toSecondOfDay() / 60 : 0);
                line(out, "TRIGGER:" + (minutes > 0 ? "-" : "") + "PT" + Math.abs(minutes) + "M");
                line(out, "ACTION:DISPLAY");
                line(out, "DESCRIPTION:" + escape(entry.title));
                line(out, "END:VALARM");
            }
            line(out, "END:VEVENT");
        }
        line(out, "END:VCALENDAR");
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String rule(CalendarData.Entry entry) {
        if (entry.repeat == 0) return "";
        String value;
        if (entry.repeat == 5) value = "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR";
        else if (entry.repeat == 6) value = "FREQ=WEEKLY;INTERVAL=2";
        else value = "FREQ=" + FREQUENCY[entry.repeat];
        if (entry.until != null) value += ";UNTIL=" + (entry.allDay ? DAY.format(entry.until) : entry.zoneId.isEmpty() ? TIME.format(entry.until.atTime(entry.time)) :
            TIME.format(entry.until.atTime(entry.time).atZone(entry.zone()).withZoneSameInstant(ZoneOffset.UTC)) + "Z");
        return value;
    }

    private static String property(String key, LocalDateTime date, CalendarData.Entry entry) {
        if (entry.allDay) return key + ";VALUE=DATE:" + DAY.format(date);
        if (entry.zoneId.equals("Z") || entry.zoneId.equals("UTC")) return key + ":" + TIME.format(date) + "Z";
        if (!entry.zoneId.isEmpty()) return key + ";TZID=" + entry.zoneId + ":" + TIME.format(date);
        return key + ":" + TIME.format(date);
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\r", "").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;");
    }

    private static String unescape(String text) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char value = text.charAt(i);
            if (value == '\\' && i + 1 < text.length()) {
                value = text.charAt(++i);
                if (value == 'n' || value == 'N') value = '\n';
            }
            result.append(value);
        }
        return result.toString();
    }

    private static void line(StringBuilder out, String text) {
        int width = 0;
        for (int i = 0; i < text.length();) {
            int code = text.codePointAt(i);
            int bytes = code < 128 ? 1 : code < 2048 ? 2 : code < 65536 ? 3 : 4;
            if (width + bytes > 75) { out.append("\r\n "); width = 1; }
            out.appendCodePoint(code);
            width += bytes;
            i += Character.charCount(code);
        }
        out.append("\r\n");
    }

    static final class ImportResult {
        final List<CalendarData.Entry> entries = new ArrayList<>();
        int skipped;
    }

    static ImportResult importEvents(String text) {
        ImportResult result = new ImportResult();
        Map<String, List<String>> fields = null;
        String unfolded = text.replaceAll("\\r?\\n[ \\t]", "");
        for (String line : unfolded.split("\\r?\\n")) {
            if (line.equalsIgnoreCase("BEGIN:VEVENT")) fields = new LinkedHashMap<>();
            else if (line.equalsIgnoreCase("END:VEVENT") && fields != null) {
                try { result.entries.add(event(fields)); }
                catch (RuntimeException unsupported) { result.skipped++; }
                fields = null;
            } else if (fields != null) {
                int colon = line.indexOf(':');
                if (colon > 0) fields.computeIfAbsent(line.substring(0, colon).toUpperCase(Locale.ROOT), key -> new ArrayList<>()).add(line.substring(colon + 1));
            }
        }
        return result;
    }

    private static String value(Map<String, List<String>> fields, String key) {
        return fields.getOrDefault(key, Collections.singletonList("")).get(0);
    }

    private static ZoneId eventZone(String key, String text) {
        if (text.endsWith("Z")) return ZoneOffset.UTC;
        int index = key.indexOf("TZID=");
        if (index < 0) return null;
        String name = key.substring(index + 5).split(";", 2)[0].replace("\"", "");
        return ZoneId.getAvailableZoneIds().stream().filter(zone -> zone.equalsIgnoreCase(name))
            .findFirst().map(ZoneId::of).orElseThrow(IllegalArgumentException::new);
    }

    private static LocalDateTime eventTime(String key, String text, ZoneId target) {
        if (text.length() == 8) return LocalDate.parse(text, DAY).atStartOfDay();
        LocalDateTime time = LocalDateTime.parse(text.endsWith("Z") ? text.substring(0, text.length() - 1) : text, TIME);
        ZoneId source = eventZone(key, text);
        return source == null || target == null ? time : time.atZone(source).withZoneSameInstant(target).toLocalDateTime();
    }

    private static String propertyKey(Map<String, List<String>> fields, String prefix) {
        return fields.keySet().stream().filter(key -> key.equals(prefix) || key.startsWith(prefix + ";")).findFirst().orElse(prefix);
    }

    private static CalendarData.Entry event(Map<String, List<String>> fields) {
        for (String key : new String[]{"RDATE", "RECURRENCE-ID", "EXRULE"}) if (fields.containsKey(propertyKey(fields, key))) throw new IllegalArgumentException();
        if ("CANCELLED".equalsIgnoreCase(value(fields, "STATUS"))) throw new IllegalArgumentException();
        String startKey = propertyKey(fields, "DTSTART");
        String startValue = value(fields, startKey);
        boolean allDay = startValue.length() == 8;
        ZoneId zone = allDay ? null : eventZone(startKey, startValue);
        LocalDateTime start = eventTime(startKey, startValue, zone);
        if (start.getYear() < 1 || start.getYear() > 9999) throw new IllegalArgumentException();
        String endKey = propertyKey(fields, "DTEND");
        LocalDateTime end = fields.containsKey(endKey) ? eventTime(endKey, value(fields, endKey), zone)
            : fields.containsKey("DURATION") ? start.plus(Duration.parse(value(fields, "DURATION"))) : allDay ? start.plusDays(1) : start;
        long duration = ChronoUnit.MINUTES.between(start, end);
        if (duration < 0 || duration > 527040) throw new IllegalArgumentException();
        Map<String, String> rule = new HashMap<>();
        for (String part : value(fields, "RRULE").split(";")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2) rule.put(pair[0], pair[1]);
        }
        int repeat = Arrays.asList(FREQUENCY).indexOf(rule.getOrDefault("FREQ", ""));
        if (repeat < 0 || !Arrays.asList("FREQ", "UNTIL", "INTERVAL", "BYDAY").containsAll(rule.keySet())) throw new IllegalArgumentException();
        if ("MO,TU,WE,TH,FR".equals(rule.get("BYDAY")) && repeat == 2) repeat = 5;
        else if (rule.containsKey("BYDAY")) throw new IllegalArgumentException();
        if ("2".equals(rule.get("INTERVAL")) && repeat == 2) repeat = 6;
        else if (!"1".equals(rule.getOrDefault("INTERVAL", "1"))) throw new IllegalArgumentException();
        LocalDate until = rule.containsKey("UNTIL") ? eventTime("UNTIL", rule.get("UNTIL"), zone).toLocalDate() : null;
        Set<LocalDate> skipped = new HashSet<>();
        String exclusion = propertyKey(fields, "EXDATE");
        for (String dates : fields.getOrDefault(exclusion, Collections.emptyList()))
            for (String date : dates.split(",")) skipped.add(eventTime(exclusion, date, zone).toLocalDate());
        int alerts = 0;
        for (String trigger : fields.getOrDefault("TRIGGER", Collections.emptyList())) {
            try {
                long minutes = Duration.parse(trigger).negated().toMinutes();
                for (int i = 0; i < CalendarData.ALERT_MINUTES.length; i++) if (CalendarData.ALERT_MINUTES[i] == minutes) alerts |= 1 << i;
            } catch (DateTimeException ignored) { }
        }
        String uid = value(fields, "UID");
        String id = uid.isEmpty() ? UUID.randomUUID().toString() :
            UUID.nameUUIDFromBytes(uid.getBytes(StandardCharsets.UTF_8)).toString();
        try { id = UUID.fromString(uid).toString(); } catch (IllegalArgumentException ignored) { }
        String title = unescape(value(fields, "SUMMARY"));
        return new CalendarData.Entry(id, title.isEmpty() ? "Event" : title, unescape(value(fields, "DESCRIPTION")),
            start.toLocalDate(), start.toLocalTime(), repeat, alerts, allDay, false, duration,
            unescape(value(fields, "LOCATION")), unescape(value(fields, "URL")), 0, until, skipped, zone == null ? "" : zone.getId());
    }
}