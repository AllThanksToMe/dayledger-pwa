package com.dayledger.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class PlannedWorkWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_TOGGLE_TASK = "com.dayledger.app.ACTION_TOGGLE_TASK";
    public static final String EXTRA_TASK_ID = "extra_task_id";
    public static final String EXTRA_WIDGET_ID = "extra_widget_id";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_TOGGLE_TASK.equals(intent.getAction())) {
            String taskId = intent.getStringExtra(EXTRA_TASK_ID);
            if (taskId != null && !taskId.isEmpty()) {
                WidgetStore.toggleTaskCompletion(context, taskId);
            }
        }
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            WidgetStore.removeWidgetMapping(context, id);
        }
    }

    public static void updateWidget(Context context, AppWidgetManager manager, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_planned_work);
        String taskId = WidgetStore.getTaskIdForWidget(context, appWidgetId);
        WidgetStore.TaskItem task = WidgetStore.findTaskById(context, taskId);

        // Tap card to open DayLedger
        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(
                context,
                appWidgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.widget_root, openPi);

        if (task == null) {
            views.setViewVisibility(R.id.widget_priority_bar, View.VISIBLE);
            views.setInt(R.id.widget_priority_bar, "setBackgroundColor", Color.parseColor("#0D9488"));
            views.setTextViewText(R.id.widget_category, "DAYLEDGER");
            views.setTextViewText(R.id.widget_priority, "SETUP");
            views.setTextViewText(R.id.widget_title, taskId == null
                    ? "Tap to open DayLedger & sync tasks"
                    : "Planned work removed or renamed");
            views.setInt(R.id.widget_title, "setPaintFlags", 0);
            views.setTextColor(R.id.widget_title, Color.parseColor("#F1F5F9"));
            views.setTextViewText(R.id.widget_meta, "Re-add widget to pick another task");
            views.setViewVisibility(R.id.widget_subtasks, View.GONE);
            views.setTextViewText(R.id.widget_toggle_btn, "Open");
            views.setInt(R.id.widget_toggle_btn, "setBackgroundResource", R.drawable.widget_btn_pending);
            views.setOnClickPendingIntent(R.id.widget_toggle_btn, openPi);
            manager.updateAppWidget(appWidgetId, views);
            return;
        }

        // Priority color
        int pColor;
        if ("High".equalsIgnoreCase(task.priority)) {
            pColor = Color.parseColor("#EF4444");
        } else if ("Low".equalsIgnoreCase(task.priority)) {
            pColor = Color.parseColor("#0D9488");
        } else {
            pColor = Color.parseColor("#F59E0B");
        }
        views.setInt(R.id.widget_priority_bar, "setBackgroundColor", task.completed ? Color.parseColor("#10B981") : pColor);

        String cat = (task.category == null || task.category.isEmpty()) ? "TASK" : task.category.toUpperCase(Locale.US);
        if (task.estimate != null && !task.estimate.isEmpty()) {
            cat = cat + " · " + task.estimate;
        }
        views.setTextViewText(R.id.widget_category, cat);
        views.setTextViewText(R.id.widget_priority, task.completed ? "DONE" : task.priority.toUpperCase(Locale.US));
        views.setTextColor(R.id.widget_priority, task.completed ? Color.parseColor("#34D399") : pColor);

        views.setTextViewText(R.id.widget_title, task.title);
        if (task.completed) {
            views.setInt(R.id.widget_title, "setPaintFlags", Paint.STRIKE_THRU_TEXT_FLAG | Paint.ANTI_ALIAS_FLAG);
            views.setTextColor(R.id.widget_title, Color.parseColor("#94A3B8"));
        } else {
            views.setInt(R.id.widget_title, "setPaintFlags", Paint.ANTI_ALIAS_FLAG);
            views.setTextColor(R.id.widget_title, Color.parseColor("#F8FAFC"));
        }

        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String dateLabel = task.dueDate == null || task.dueDate.isEmpty()
                ? "No date"
                : (today.equals(task.dueDate) ? "Today" : task.dueDate);
        String meta = dateLabel;
        if (task.reminderTime != null && !task.reminderTime.isEmpty()) {
            meta += " · " + task.reminderTime;
        }
        if (task.recur != null && !task.recur.isEmpty() && !"None".equalsIgnoreCase(task.recur)) {
            meta += " · " + task.recur;
        }
        views.setTextViewText(R.id.widget_meta, meta);

        if (task.subtasksTotal > 0) {
            views.setViewVisibility(R.id.widget_subtasks, View.VISIBLE);
            views.setTextViewText(R.id.widget_subtasks, task.subtasksDone + "/" + task.subtasksTotal + " steps");
        } else {
            views.setViewVisibility(R.id.widget_subtasks, View.GONE);
        }

        // Interactive Done / Undo button
        Intent toggleIntent = new Intent(context, PlannedWorkWidgetProvider.class);
        toggleIntent.setAction(ACTION_TOGGLE_TASK);
        toggleIntent.putExtra(EXTRA_TASK_ID, task.id);
        toggleIntent.putExtra(EXTRA_WIDGET_ID, appWidgetId);
        PendingIntent togglePi = PendingIntent.getBroadcast(
                context,
                appWidgetId + 10000,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setTextViewText(R.id.widget_toggle_btn, task.completed ? "Undo" : "Done");
        views.setInt(R.id.widget_toggle_btn, "setBackgroundResource",
                task.completed ? R.drawable.widget_btn_done : R.drawable.widget_btn_pending);
        views.setOnClickPendingIntent(R.id.widget_toggle_btn, togglePi);

        manager.updateAppWidget(appWidgetId, views);
    }
}
