package com.dayledger.app;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class PlannedWorkWidgetConfigActivity extends AppCompatActivity {

    private int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);

        Intent intent = getIntent();
        if (intent != null && intent.getExtras() != null) {
            appWidgetId = intent.getExtras().getInt(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
            );
        }
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }

        setContentView(R.layout.activity_widget_config);

        List<WidgetStore.TaskItem> tasks = WidgetStore.loadTasks(this);
        Collections.sort(tasks, new Comparator<WidgetStore.TaskItem>() {
            @Override
            public int compare(WidgetStore.TaskItem a, WidgetStore.TaskItem b) {
                if (a.completed != b.completed) return a.completed ? 1 : -1;
                String da = a.dueDate == null ? "9999-99-99" : a.dueDate;
                String db = b.dueDate == null ? "9999-99-99" : b.dueDate;
                return da.compareTo(db);
            }
        });

        ListView listView = findViewById(R.id.config_task_list);
        TextView emptyView = findViewById(R.id.config_empty_text);
        Button openAppBtn = findViewById(R.id.config_open_app_btn);

        openAppBtn.setOnClickListener(v -> {
            Intent open = new Intent(this, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(open);
            finish();
        });

        if (tasks.isEmpty()) {
            listView.setVisibility(View.GONE);
            emptyView.setVisibility(View.VISIBLE);
            openAppBtn.setVisibility(View.VISIBLE);
        } else {
            emptyView.setVisibility(View.GONE);
            openAppBtn.setVisibility(View.GONE);
            listView.setAdapter(new TaskAdapter(tasks));
            listView.setOnItemClickListener((parent, view, position, id) -> {
                WidgetStore.TaskItem chosen = tasks.get(position);
                WidgetStore.setTaskIdForWidget(this, appWidgetId, chosen.id);
                AppWidgetManager manager = AppWidgetManager.getInstance(this);
                PlannedWorkWidgetProvider.updateWidget(this, manager, appWidgetId);

                Intent result = new Intent();
                result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
                setResult(RESULT_OK, result);
                finish();
            });
        }
    }

    private class TaskAdapter extends BaseAdapter {
        private final List<WidgetStore.TaskItem> items;
        private final String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

        TaskAdapter(List<WidgetStore.TaskItem> items) {
            this.items = items;
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Object getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView != null
                    ? convertView
                    : LayoutInflater.from(PlannedWorkWidgetConfigActivity.this)
                    .inflate(R.layout.item_widget_task, parent, false);

            WidgetStore.TaskItem t = items.get(position);
            TextView title = v.findViewById(R.id.item_task_title);
            TextView meta = v.findViewById(R.id.item_task_meta);
            TextView badge = v.findViewById(R.id.item_task_badge);

            title.setText(t.title);
            title.setTextColor(t.completed ? Color.parseColor("#94A3B8") : Color.parseColor("#F8FAFC"));

            String dateStr = t.dueDate == null || t.dueDate.isEmpty()
                    ? "No date"
                    : (today.equals(t.dueDate) ? "Today" : t.dueDate);
            String m = dateStr;
            if (t.reminderTime != null && !t.reminderTime.isEmpty()) m += " · " + t.reminderTime;
            if (t.category != null && !t.category.isEmpty()) m += " · " + t.category;
            if (t.subtasksTotal > 0) m += " · " + t.subtasksDone + "/" + t.subtasksTotal + " steps";
            meta.setText(m);

            badge.setText(t.completed ? "DONE" : t.priority.toUpperCase(Locale.US));
            if (t.completed) {
                badge.setTextColor(Color.parseColor("#34D399"));
            } else if ("High".equalsIgnoreCase(t.priority)) {
                badge.setTextColor(Color.parseColor("#EF4444"));
            } else if ("Low".equalsIgnoreCase(t.priority)) {
                badge.setTextColor(Color.parseColor("#0D9488"));
            } else {
                badge.setTextColor(Color.parseColor("#F59E0B"));
            }
            return v;
        }
    }
}
