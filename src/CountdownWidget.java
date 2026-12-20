package app.pixelcalender;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.time.LocalDate;

public final class CountdownWidget extends AppWidgetProvider {
    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, CountdownWidget.class));
        if (ids.length > 0) new CountdownWidget().onUpdate(context, manager, ids);
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        manager.updateAppWidget(ids, preview(context));
    }

    static RemoteViews preview(Context context) {
        CalendarData data = new CalendarData(context);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        String label = DayExtras.countdown(data, LocalDate.now());
        views.setTextViewText(R.id.widget_date, label.isEmpty() ? UiWords.get(data.locale(), "Countdown") : label);
        views.setViewVisibility(R.id.widget_agenda, android.view.View.GONE);
        DayExtras.applyPhoto(context, views);
        String date = data.prefs.getString("countdownDate", LocalDate.now().toString());
        Intent open = new Intent(context, MainActivity.class).setData(android.net.Uri.parse("pixelcalender://countdown/" + date))
            .putExtra("day", date).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE));
        return views;
    }
}