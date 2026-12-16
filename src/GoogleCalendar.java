package app.pixelcalender;

import android.content.*;
import android.database.Cursor;
import android.provider.CalendarContract.Attendees;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Events;
import java.time.*;
import java.util.*;

final class GoogleCalendar {
    static final class Choice {
        final long id;
        final String name;
        Choice(long id, String name) { this.id = id; this.name = name; }
    }

    static List<Choice> writable(ContentResolver resolver) {
        List<Choice> list = new ArrayList<>();
        String selection = Calendars.ACCOUNT_TYPE + "=? AND " + Calendars.CALENDAR_ACCESS_LEVEL + ">=?";
        try (Cursor cursor = resolver.query(Calendars.CONTENT_URI,
                new String[]{Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME},
                selection, new String[]{"com.google", String.valueOf(Calendars.CAL_ACCESS_CONTRIBUTOR)},
                Calendars.CALENDAR_DISPLAY_NAME + " ASC")) {
            if (cursor != null) while (cursor.moveToNext()) {
                list.add(new Choice(cursor.getLong(0), cursor.getString(1) + " (" + cursor.getString(2) + ")"));
            }
        }
        return list;
    }

    static final class Event {
        final long calendarId;
        final String title, notes, location;
        final boolean allDay, recurring;
        final ZoneId zone;
        final LocalDateTime start, end;
        Event(long calendarId, String title, String notes, String location, boolean allDay, boolean recurring,
              ZoneId zone, LocalDateTime start, LocalDateTime end) {
            this.calendarId = calendarId;
            this.title = title;
            this.notes = notes;
            this.location = location;
            this.allDay = allDay;
            this.recurring = recurring;
            this.zone = zone;
            this.start = start;
            this.end = end;
        }
    }

    static Event load(ContentResolver resolver, long id) {
        try (Cursor cursor = resolver.query(ContentUris.withAppendedId(Events.CONTENT_URI, id),
                new String[]{Events.CALENDAR_ID, Events.TITLE, Events.DESCRIPTION, Events.EVENT_LOCATION,
                    Events.ALL_DAY, Events.RRULE, Events.EVENT_TIMEZONE, Events.DTSTART, Events.DTEND, Events.RDATE},
                null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) return null;
            boolean allDay = cursor.getInt(4) != 0;
            ZoneId zone = ZoneId.systemDefault();
            if (allDay) zone = ZoneOffset.UTC;
            else if (cursor.getString(6) != null) {
                try { zone = ZoneId.of(cursor.getString(6)); } catch (DateTimeException ignored) { }
            }
            long start = cursor.getLong(7);
            long end = cursor.isNull(8) ? start + (allDay ? 86400000L : 3600000L) : cursor.getLong(8);
            boolean recurring = !empty(cursor.getString(5)).isEmpty() || !empty(cursor.getString(9)).isEmpty();
            return new Event(cursor.getLong(0), empty(cursor.getString(1)), empty(cursor.getString(2)), empty(cursor.getString(3)),
                allDay, recurring, zone, LocalDateTime.ofInstant(Instant.ofEpochMilli(start), zone),
                LocalDateTime.ofInstant(Instant.ofEpochMilli(end), zone));
        }
    }

    static void save(ContentResolver resolver, long id, Event event, Set<String> invitees) throws Exception {
        ArrayList<ContentProviderOperation> operations = new ArrayList<>();
        ContentValues values = new ContentValues();
        values.put(Events.TITLE, event.title);
        values.put(Events.DESCRIPTION, event.notes);
        values.put(Events.EVENT_LOCATION, event.location);
        values.put(Events.DTSTART, event.start.atZone(event.zone).toInstant().toEpochMilli());
        values.put(Events.DTEND, event.end.atZone(event.zone).toInstant().toEpochMilli());
        values.put(Events.EVENT_TIMEZONE, event.zone.getId());
        values.put(Events.ALL_DAY, event.allDay ? 1 : 0);
        if (!invitees.isEmpty()) values.put(Events.HAS_ATTENDEE_DATA, 1);
        if (id < 0) {
            values.put(Events.CALENDAR_ID, event.calendarId);
            operations.add(ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(values).build());
        } else {
            operations.add(ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, id))
                .withValues(values).withExpectedCount(1).build());
            try (Cursor cursor = resolver.query(Attendees.CONTENT_URI, new String[]{Attendees.ATTENDEE_EMAIL},
                    Attendees.EVENT_ID + "=?", new String[]{Long.toString(id)}, null)) {
                if (cursor != null) while (cursor.moveToNext()) {
                    String existing = cursor.getString(0);
                    if (existing != null) invitees.remove(existing.toLowerCase(Locale.ROOT));
                }
            }
        }
        for (String email : invitees) {
            ContentProviderOperation.Builder attendee = ContentProviderOperation.newInsert(Attendees.CONTENT_URI)
                .withValue(Attendees.ATTENDEE_EMAIL, email).withValue(Attendees.ATTENDEE_RELATIONSHIP, Attendees.RELATIONSHIP_ATTENDEE)
                .withValue(Attendees.ATTENDEE_TYPE, Attendees.TYPE_REQUIRED).withValue(Attendees.ATTENDEE_STATUS, Attendees.ATTENDEE_STATUS_INVITED);
            if (id < 0) attendee.withValueBackReference(Attendees.EVENT_ID, 0);
            else attendee.withValue(Attendees.EVENT_ID, id);
            operations.add(attendee.build());
        }
        resolver.applyBatch(android.provider.CalendarContract.AUTHORITY, operations);
    }

    private static String empty(String value) { return value == null ? "" : value; }
}