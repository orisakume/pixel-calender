package app.pixelcalender;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class AgendaWidget extends AppWidgetProvider {
    static void refresh(Context context) {
        MonthWidget.refresh(context);
        CountdownWidget.refresh(context);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, AgendaWidget.class));
        if (ids.length > 0) new AgendaWidget().onUpdate(context, manager, ids);
    }
    @Override public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (Intent.ACTION_DATE_CHANGED.equals(intent.getAction()) || Intent.ACTION_TIMEZONE_CHANGED.equals(intent.getAction())) refresh(context);
    }
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        manager.updateAppWidget(ids, preview(context));
    }

    static RemoteViews preview(Context context) {
        CalendarData data = new CalendarData(context);
        LocalDate now = LocalDate.now();
        List<String> lines = new ArrayList<>();
        for (CalendarData.Holiday holiday : data.displayedHolidays(now.getYear()).getOrDefault(now, Collections.emptyList())) lines.add(UiWords.get(data.locale(), holiday.name));
        List<CalendarData.Entry> entries = data.entries();
        entries.removeIf(entry -> !data.visible(entry));
        entries.sort(Comparator.comparing(item -> item.time));
        for (CalendarData.Entry item : entries) {
            List<LocalDate> occurrences = item.occurrencesOn(now);
            if (occurrences.isEmpty()) continue;
            java.time.LocalDateTime starts = item.displayStart(occurrences.get(0));
            lines.add(item.allDay || !starts.toLocalDate().equals(now) ? item.title : data.time(starts.toLocalTime()) + "  " + item.title);
        }
        for (Organizer.Task task : new Organizer(data).tasks()) if (!task.done && now.equals(task.due)) lines.add("\u2610  " + task.title);
        for (CalendarData.LinkedItem item : data.linked(now, now).getOrDefault(now, Collections.emptyList())) {
            if (item.birthday && entries.stream().anyMatch(entry -> entry.birthday && entry.occurs(now) && entry.title.equalsIgnoreCase(item.title))) continue;
            lines.add(item.birthday ? "✦  " + item.title : item.time == null ? "◇  " + item.title : data.time(item.time) + "  " + item.title);
        }
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        views.setTextViewText(R.id.widget_date, now.format(DateTimeFormatter.ofPattern("EEE, MMM d", data.locale())));
        views.setTextViewText(R.id.widget_agenda, lines.isEmpty() ? UiWords.get(data.locale(), "Nothing scheduled") : String.join("\n", lines));
        Intent open = new Intent(context, MainActivity.class);
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE));
        DayExtras.applyPhoto(context, views);
        return views;
    }
}