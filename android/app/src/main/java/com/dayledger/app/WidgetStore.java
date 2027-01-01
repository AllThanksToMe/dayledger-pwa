package com.dayledger.app;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class WidgetStore {
    public static final String PREFS_NAME = "dayledger_widget_store";
    private static final String KEY_STATE_JSON = "state_json";
    private static final String KEY_PENDING_TOGGLES = "pending_toggles";
    private static final String KEY_WIDGET_TASK_PREFIX = "widget_task_";

    public static class TaskItem {
        public String id;
        public String title;
        public String dueDate;
        public String reminderTime;
        public String priority;
        public String category;
        public String estimate;
        public String recur;
        public boolean completed;
        public int subtasksDone;
        public int subtasksTotal;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void saveStateJson(Context ctx, String json) {
        if (json == null || json.isEmpty()) return;
        prefs(ctx).edit().putString(KEY_STATE_JSON, json).apply();
        notifyAllWidgets(ctx);
    }

    public static String getStateJson(Context ctx) {
        return prefs(ctx).getString(KEY_STATE_JSON, null);
    }

    public static void setTaskIdForWidget(Context ctx, int appWidgetId, String taskId) {
        prefs(ctx).edit().putString(KEY_WIDGET_TASK_PREFIX + appWidgetId, taskId).apply();
    }

    public static String getTaskIdForWidget(Context ctx, int appWidgetId) {
        return prefs(ctx).getString(KEY_WIDGET_TASK_PREFIX + appWidgetId, null);
    }

    public static void removeWidgetMapping(Context ctx, int appWidgetId) {
        prefs(ctx).edit().remove(KEY_WIDGET_TASK_PREFIX + appWidgetId).apply();
    }

    public static List<TaskItem> loadTasks(Context ctx) {
        List<TaskItem> list = new ArrayList<>();
        String json = getStateJson(ctx);
        if (json == null) return list;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray tasks = root.optJSONArray("tasks");
            if (tasks == null) return list;
            for (int i = 0; i < tasks.length(); i++) {
                JSONObject o = tasks.optJSONObject(i);
                if (o == null) continue;
                TaskItem item = new TaskItem();
                item.id = o.optString("id", "");
                item.title = o.optString("title", "Untitled task");
                item.dueDate = o.optString("dueDate", "");
                item.reminderTime = o.optString("reminderTime", "");
                item.priority = o.optString("priority", "Medium");
                item.category = o.optString("category", "General");
                item.estimate = o.optString("estimate", "");
                item.recur = o.optString("recur", "");
                item.completed = o.optBoolean("completed", false);
                JSONArray subs = o.optJSONArray("subtasks");
                if (subs != null) {
                    item.subtasksTotal = subs.length();
                    int done = 0;
                    for (int j = 0; j < subs.length(); j++) {
                        JSONObject s = subs.optJSONObject(j);
                        if (s != null && s.optBoolean("done", false)) done++;
                    }
                    item.subtasksDone = done;
                }
                list.add(item);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public static TaskItem findTaskById(Context ctx, String taskId) {
        if (taskId == null) return null;
        for (TaskItem t : loadTasks(ctx)) {
            if (taskId.equals(t.id)) return t;
        }
        return null;
    }

    public static boolean toggleTaskCompletion(Context ctx, String taskId) {
        String json = getStateJson(ctx);
        if (json == null || taskId == null) return false;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray tasks = root.optJSONArray("tasks");
            if (tasks == null) return false;
            boolean updated = false;
            boolean newCompleted = false;
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            for (int i = 0; i < tasks.length(); i++) {
                JSONObject o = tasks.optJSONObject(i);
                if (o != null && taskId.equals(o.optString("id", ""))) {
                    newCompleted = !o.optBoolean("completed", false);
                    o.put("completed", newCompleted);
                    o.put("completedDate", newCompleted ? today : "");
                    updated = true;
                    break;
                }
            }
            if (!updated) return false;

            // Save updated JSON and enqueue toggle for WebView sync
            SharedPreferences p = prefs(ctx);
            String pendingRaw = p.getString(KEY_PENDING_TOGGLES, "[]");
            JSONArray pending;
            try {
                pending = new JSONArray(pendingRaw);
            } catch (Exception e) {
                pending = new JSONArray();
            }
            JSONObject entry = new JSONObject();
            entry.put("id", taskId);
            entry.put("completed", newCompleted);
            entry.put("completedDate", newCompleted ? today : "");
            pending.put(entry);

            p.edit()
                    .putString(KEY_STATE_JSON, root.toString())
                    .putString(KEY_PENDING_TOGGLES, pending.toString())
                    .apply();

            notifyAllWidgets(ctx);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static String consumePendingTogglesJson(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String raw = p.getString(KEY_PENDING_TOGGLES, "[]");
        if (raw == null || raw.isEmpty() || "[]".equals(raw)) {
            return "[]";
        }
        p.edit().putString(KEY_PENDING_TOGGLES, "[]").apply();
        return raw;
    }

    public static void notifyAllWidgets(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, PlannedWorkWidgetProvider.class));
        if (ids != null && ids.length > 0) {
            Intent intent = new Intent(ctx, PlannedWorkWidgetProvider.class);
            intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            ctx.sendBroadcast(intent);
        }
    }
}
