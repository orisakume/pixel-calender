package app.pixelcalender;

import android.app.*;
import android.content.*;
import android.net.Uri;
import java.time.LocalDate;
import java.util.Map;

public final class ReminderReceiver extends BroadcastReceiver {
    private static final String FIRE = "app.pixelcalender.REMINDER";
    private static final String SNOOZE = "app.pixelcalender.SNOOZE";
    private static final String SNOOZED = "app.pixelcalender.SNOOZED";
    private static final String DONE = "app.pixelcalender.DONE";
    private static final long SNOOZE_MILLIS = 10 * 60_000L;

    private static String key(String action, String id, String date) {
        return action + "/" + id + "/" + date;
    }

    private static PendingIntent operation(Context context, String action, String id, String token, LocalDate occurrence, int flags) {
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(action)
            .setData(Uri.fromParts("entry", id + "/" + token, null));
        if (occurrence != null) intent.putExtra("date", occurrence.toString());
        return PendingIntent.getBroadcast(context, 0, intent, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void alarm(Context context, long at, PendingIntent pending) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
        } catch (SecurityException noExactAccess) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
        }
    }

    private static void cancelAlarm(Context context, String action, String id, String token) {
        PendingIntent pending = operation(context, action, id, token, null, PendingIntent.FLAG_NO_CREATE);
        if (pending != null) {
            context.getSystemService(AlarmManager.class).cancel(pending);
            pending.cancel();
        }
    }

    static void cancel(Context context, CalendarData.Entry entry) {
        for (int i = 0; i < CalendarData.ALERT_MINUTES.length; i++) cancelAlarm(context, FIRE, entry.id, Integer.toString(i));
        CalendarData data = new CalendarData(context);
        SharedPreferences.Editor cleanup = data.prefs.edit();
        String snoozePrefix = key(SNOOZED, entry.id, "");
        String donePrefix = key(DONE, entry.id, "");
        for (String key : data.prefs.getAll().keySet()) {
            if (key.startsWith(snoozePrefix)) {
                cancelAlarm(context, SNOOZED, entry.id, key.substring(snoozePrefix.length()));
                cleanup.remove(key);
            } else if (key.startsWith(donePrefix)) cleanup.remove(key);
        }
        cleanup.apply();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        for (android.service.notification.StatusBarNotification notification : manager.getActiveNotifications()) {
            String tag = notification.getTag();
            if (tag != null && tag.startsWith(entry.id + "/")) manager.cancel(tag, 1);
        }
    }

    private static void scheduleSlot(Context context, CalendarData.Entry entry, int slot, long now) {
        if ((entry.alerts & (1 << slot)) == 0) return;
        int minutes = CalendarData.ALERT_MINUTES[slot];
        LocalDate occurrence = entry.nextOccurrence(now, minutes);
        if (occurrence != null) alarm(context, entry.alarmTime(occurrence, minutes),
            operation(context, FIRE, entry.id, Integer.toString(slot), occurrence, PendingIntent.FLAG_UPDATE_CURRENT));
    }

    static void schedule(Context context, CalendarData.Entry entry) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < CalendarData.ALERT_MINUTES.length; i++) scheduleSlot(context, entry, i, now);
    }

    @Override public void onReceive(Context context, Intent intent) {
        CalendarData data = new CalendarData(context);
        String action = intent.getAction();
        Uri uri = intent.getData();
        if (uri == null) {
            recover(context, data);
            AgendaWidget.refresh(context);
            return;
        }
        String[] tokens = uri.getSchemeSpecificPart().split("/", 2);
        String date = intent.getStringExtra("date");
        if (tokens.length != 2 || date == null) return;
        LocalDate occurrence = LocalDate.parse(date);
        for (CalendarData.Entry entry : data.entries()) {
            if (!entry.id.equals(tokens[0]) || !entry.reminder || !entry.occurs(occurrence)) continue;
            handle(context, data, entry, occurrence, tokens[1], action);
            return;
        }
    }

    private void handle(Context context, CalendarData data, CalendarData.Entry entry,
                        LocalDate occurrence, String token, String action) {
        String date = occurrence.toString();
        String tag = entry.id + "/" + date;
        String done = key(DONE, entry.id, date);
        String snoozed = key(SNOOZED, entry.id, date);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        long now = System.currentTimeMillis();

        if (DONE.equals(action)) {
            data.prefs.edit().putLong(done, occurrence.toEpochDay()).remove(snoozed).apply();
            cancelAlarm(context, SNOOZED, entry.id, date);
            manager.cancel(tag, 1);
            return;
        }
        if (FIRE.equals(action)) {
            int slot = Integer.parseInt(token);
            if ((entry.alerts & (1 << slot)) == 0) return;
            scheduleSlot(context, entry, slot, Math.max(now, entry.alarmTime(occurrence, CalendarData.ALERT_MINUTES[slot])));
            if (data.prefs.getLong(snoozed, 0) > now) return;
        }
        if (data.prefs.contains(done)) return;
        if (SNOOZE.equals(action)) {
            long at = now + SNOOZE_MILLIS;
            data.prefs.edit().putLong(snoozed, at).apply();
            scheduleSnooze(context, entry.id, occurrence, at);
            manager.cancel(tag, 1);
            return;
        }
        if (SNOOZED.equals(action)) {
            if (!data.prefs.contains(snoozed)) return;
            data.prefs.edit().remove(snoozed).apply();
        }
        manager.createNotificationChannel(new NotificationChannel("reminders", word(data, "Reminders"), NotificationManager.IMPORTANCE_HIGH));
        if (!manager.areNotificationsEnabled()) return;
        Intent open = new Intent(context, MainActivity.class).setData(Uri.fromParts("entry", tag, null)).putExtra("day", entry.displayStart(occurrence).toLocalDate().toString());
        PendingIntent link = PendingIntent.getActivity(context, 1, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String message = entry.note.isEmpty() ? word(data, entry.birthday ? "Birthday" : "Reminder") : entry.note;
        manager.notify(tag, 1, new Notification.Builder(context, "reminders").setSmallIcon(R.drawable.calendar_icon)
            .setContentTitle(entry.title).setContentText(message).setContentIntent(link).setAutoCancel(true)
            .addAction(new Notification.Action.Builder(null, word(data, "Snooze 10 min"),
                operation(context, SNOOZE, entry.id, date, occurrence, PendingIntent.FLAG_UPDATE_CURRENT)).build())
            .addAction(new Notification.Action.Builder(null, word(data, "Done"),
                operation(context, DONE, entry.id, date, occurrence, PendingIntent.FLAG_UPDATE_CURRENT)).build()).build());
    }

    private static String word(CalendarData data, String key) {
        return UiWords.get(data.locale(), key);
    }

    private static void scheduleSnooze(Context context, String id, LocalDate occurrence, long at) {
        alarm(context, at, operation(context, SNOOZED, id, occurrence.toString(), occurrence, PendingIntent.FLAG_UPDATE_CURRENT));
    }

    private static void recover(Context context, CalendarData data) {
        for (CalendarData.Entry entry : data.entries()) schedule(context, entry);
        long now = System.currentTimeMillis();
        long cutoff = LocalDate.now().minusDays(31).toEpochDay();
        SharedPreferences.Editor cleanup = data.prefs.edit();
        for (Map.Entry<String,?> saved : data.prefs.getAll().entrySet()) {
            String key = saved.getKey();
            if (!(saved.getValue() instanceof Long)) continue;
            long value = (Long) saved.getValue();
            if (key.startsWith(DONE + "/") && value < cutoff) cleanup.remove(key);
            if (key.startsWith(SNOOZED + "/")) {
                String[] elements = key.split("/", 3);
                if (value < now - 86_400_000L) cleanup.remove(key);
                else scheduleSnooze(context, elements[1], LocalDate.parse(elements[2]), Math.max(now + 1000, value));
            }
        }
        cleanup.apply();
    }
}