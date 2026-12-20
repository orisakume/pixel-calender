package app.pixelcalender;

import java.time.LocalDate;
import java.util.*;
import org.json.*;

final class Organizer {
    private final CalendarData data;

    Organizer(CalendarData data) { this.data = data; }

    static final class Task {
        final String id, title;
        final LocalDate due;
        final boolean done;

        Task(String id, String title, LocalDate due, boolean done) {
            this.id = id;
            this.title = title;
            this.due = due;
            this.done = done;
        }

        JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("title", title).put("due", due == null ? "" : due.toString()).put("done", done);
        }
    }

    List<Task> tasks() {
        List<Task> tasks = new ArrayList<>();
        JSONArray rows = rows("tasks");
        for (int i = 0; i < rows.length(); i++) {
            JSONObject item = rows.optJSONObject(i);
            if (item == null || item.optString("id").isEmpty()) continue;
            String due = item.optString("due");
            try { tasks.add(new Task(item.getString("id"), item.getString("title"), due.isEmpty() ? null : LocalDate.parse(due), item.optBoolean("done"))); }
            catch (JSONException | java.time.DateTimeException invalid) { }
        }
        tasks.sort(Comparator.comparing((Task task) -> task.done).thenComparing(task -> task.due, Comparator.nullsLast(Comparator.naturalOrder())));
        return tasks;
    }

    boolean task(Task task, boolean remove) {
        List<Task> tasks = tasks();
        tasks.removeIf(existing -> existing.id.equals(task.id));
        if (!remove) tasks.add(task);
        JSONArray rows = new JSONArray();
        try { for (Task item : tasks) rows.put(item.json()); }
        catch (JSONException failure) { return false; }
        boolean saved = data.prefs.edit().putString("tasks", rows.toString()).commit();
        if (saved) AgendaWidget.refresh(data.context);
        return saved;
    }

    List<CalendarData.Entry> templates() {
        List<CalendarData.Entry> templates = new ArrayList<>();
        JSONArray rows = rows("templates");
        for (int i = 0; i < rows.length(); i++) {
            try { templates.add(CalendarData.decode(rows.getJSONObject(i))); }
            catch (JSONException | java.time.DateTimeException invalid) { }
        }
        return templates;
    }

    boolean template(CalendarData.Entry event, boolean remove) {
        List<CalendarData.Entry> list = templates();
        list.removeIf(item -> item.id.equals(event.id));
        if (!remove) list.add(event);
        JSONArray rows = new JSONArray();
        try { for (CalendarData.Entry item : list) rows.put(CalendarData.encode(item)); }
        catch (JSONException error) { return false; }
        return data.prefs.edit().putString("templates", rows.toString()).commit();
    }

    JSONArray rows(String key) {
        try { return new JSONArray(data.prefs.getString(key, "[]")); }
        catch (JSONException invalid) { return new JSONArray(); }
    }
}