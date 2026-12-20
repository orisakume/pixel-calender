package app.pixelcalender;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class QuickEntry {
    private static final Pattern ALERT = Pattern.compile("(?i)\\s*,?\\s+remind me (\\d+|an?|one|ten|thirty) (minute|hour|day|week)s? before\\s*$");
    private static final Pattern AT = Pattern.compile("(?i)\\s+at\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\s*$");
    private static final Pattern DATE = Pattern.compile("(?i)\\s+(today|tomorrow|(?:(?:next|this) )?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)|\\d{4}-\\d{2}-\\d{2})\\s*$");

    static CalendarData.Entry parse(String input, LocalDate today, LocalDate selected) {
        String title = input.trim();
        Integer alerts = null;
        Matcher alert = ALERT.matcher(title);
        if (alert.find()) {
            String raw = alert.group(1).toLowerCase(Locale.ROOT);
            long number = raw.equals("ten") ? 10 : raw.equals("thirty") ? 30
                : Character.isDigit(raw.charAt(0)) ? Long.parseLong(raw) : 1;
            String unit = alert.group(2).toLowerCase(Locale.ROOT);
            long minutes = Math.multiplyExact(number, unit.equals("week") ? 10080 : unit.equals("day") ? 1440 : unit.equals("hour") ? 60 : 1);
            for (int i = 0; i < CalendarData.ALERT_MINUTES.length; i++) {
                if (minutes == CalendarData.ALERT_MINUTES[i]) alerts = 1 << i;
            }
            if (alerts == null) throw new IllegalArgumentException("Choose a supported reminder interval in the editor.");
            title = title.substring(0, alert.start()).trim();
        }
        LocalTime time = LocalTime.of(9, 0);
        Matcher at = AT.matcher(title);
        boolean timed = at.find();
        if (timed) {
            int hour = Integer.parseInt(at.group(1));
            int minute = at.group(2) == null ? 0 : Integer.parseInt(at.group(2));
            if (at.group(3) != null) {
                if (hour < 1 || hour > 12) throw new DateTimeException("Invalid hour");
                hour = hour % 12 + ("pm".equalsIgnoreCase(at.group(3)) ? 12 : 0);
            }
            time = LocalTime.of(hour, minute);
            title = title.substring(0, at.start()).trim();
        }
        LocalDate day = selected;
        Matcher date = DATE.matcher(title);
        if (date.find()) {
            String phrase = date.group(1).toLowerCase(Locale.ROOT);
            if (phrase.equals("today")) day = today;
            else if (phrase.equals("tomorrow")) day = today.plusDays(1);
            else if (Character.isDigit(phrase.charAt(0))) day = LocalDate.parse(phrase, DateTimeFormatter.ISO_LOCAL_DATE);
            else {
                String weekday = phrase.substring(phrase.lastIndexOf(' ') + 1).toUpperCase(Locale.ROOT);
                DayOfWeek target = DayOfWeek.valueOf(weekday);
                day = today.with(phrase.startsWith("next ") ? TemporalAdjusters.next(target) : TemporalAdjusters.nextOrSame(target));
            }
            title = title.substring(0, date.start()).trim();
        }
        if (title.isEmpty() || day.getYear() < 1 || day.getYear() > 9999) throw new IllegalArgumentException("Enter an event title and valid date.");
        return new CalendarData.Entry(UUID.randomUUID().toString(), title, "", day, time, 0, alerts == null ? 0 : alerts,
            !timed, false, timed ? 60 : 1440, "", "", 0, null, Collections.emptySet());
    }

    private QuickEntry() {}
}