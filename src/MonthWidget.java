package app.pixelcalender;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

public class MonthWidget extends AppWidgetProvider {
    public static final class Small extends MonthWidget {}
    public static final class Large extends MonthWidget {}
    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (MonthWidget widget : new MonthWidget[]{new Small(), new MonthWidget(), new Large()}) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, widget.getClass()));
            if (ids.length > 0) widget.onUpdate(context, manager, ids);
        }
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        manager.updateAppWidget(ids, preview(context));
    }

    static RemoteViews preview(Context context) {
        CalendarData data = new CalendarData(context);
        LocalDate today = LocalDate.now();
        LocalDate first = today.withDayOfMonth(1);
        LocalDate last = first.plusMonths(1).minusDays(1);
        LocalDate gridStart = first.minusDays(first.getDayOfWeek().getValue() % 7);
        Map<LocalDate, List<CalendarData.LinkedItem>> linked = data.linked(first, last);
        Map<LocalDate, List<CalendarData.Holiday>> holidays = data.displayedHolidays(today.getYear());
        List<CalendarData.Entry> entries = data.entries();
        entries.removeIf(entry -> !data.visible(entry));
        java.util.Set<LocalDate> due = new java.util.HashSet<>();
        for (Organizer.Task task : new Organizer(data).tasks()) if (!task.done && task.due != null) due.add(task.due);
        RemoteViews layout = view(context, R.layout.month_widget);
        layout.setTextViewText(R.id.month_heading, today.format(DateTimeFormatter.ofPattern("LLLL yyyy", data.locale())));
        layout.setOnClickPendingIntent(R.id.month_heading, open(context, today));
        RemoteViews headers = view(context, R.layout.month_widget_row);
        for (int i = 0; i < 7; i++) {
            RemoteViews cell = view(context, R.layout.month_widget_cell);
            cell.setTextViewText(R.id.month_day, gridStart.plusDays(i).format(DateTimeFormatter.ofPattern("EEEEE", data.locale())));
            cell.setTextColor(R.id.month_day, 0xffb8c7ee);
            headers.addView(R.id.month_row, cell);
        }
        layout.removeAllViews(R.id.month_rows);
        layout.addView(R.id.month_rows, headers);

        for (LocalDate week = gridStart; !week.isAfter(last); week = week.plusWeeks(1)) {
            RemoteViews row = view(context, R.layout.month_widget_row);
            for (int i = 0; i < 7; i++) {
                LocalDate day = week.plusDays(i);
                RemoteViews cell = view(context, R.layout.month_widget_cell);
                boolean inMonth = !day.isBefore(first) && !day.isAfter(last);
                if (inMonth) {
                    boolean event = due.contains(day) || linked.containsKey(day) || holidays.containsKey(day) || entries.stream().anyMatch(entry -> entry.covers(day));
                    cell.setTextViewText(R.id.month_day, day.getDayOfMonth() + (event ? "·" : ""));
                    cell.setContentDescription(R.id.month_day, day.toString());
                    cell.setOnClickPendingIntent(R.id.month_day, open(context, day));
                    if (day.equals(today)) cell.setInt(R.id.month_day, "setBackgroundResource", R.drawable.widget_glass_day);
                }
                row.addView(R.id.month_row, cell);
            }
            layout.addView(R.id.month_rows, row);
        }
        DayExtras.applyPhoto(context, layout);
        return layout;
    }

    private static RemoteViews view(Context context, int layout) {
        return new RemoteViews(context.getPackageName(), layout);
    }

    private static PendingIntent open(Context context, LocalDate day) {
        Intent intent = new Intent(context, MainActivity.class).setData(Uri.parse("pixelcalender://widget/" + day))
            .putExtra("day", day.toString()).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}