package com.nodieu.videonotebook;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Home screen widget: the Up next video, videos due today and the posting streak. */
public class NodieuWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) { update(c); }

    static void update(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, NodieuWidget.class));
        if (ids == null || ids.length == 0) return;

        VideoStore store = new VideoStore(c);
        List<VideoItem> videos = store.load();
        List<Folder> folders = store.loadFolders();
        List<String> order = new ArrayList<String>();
        for (Folder f : folders) if (!f.archived) order.add(f.id);
        order.add("");
        VideoItem next = null;
        String folderName = "";
        int pos = 0, count = 0;
        for (String id : order) {
            List<VideoItem> in = new ArrayList<VideoItem>();
            for (VideoItem v : videos) if (id.equals(v.folderId == null ? "" : v.folderId)) in.add(v);
            for (int i = 0; i < in.size(); i++) {
                if (!in.get(i).published) { next = in.get(i); pos = i + 1; count = in.size(); break; }
            }
            if (next != null) {
                folderName = "Unsorted";
                for (Folder f : folders) if (f.id.equals(id)) folderName = f.name;
                break;
            }
        }
        Calendar end = Calendar.getInstance();
        end.set(Calendar.HOUR_OF_DAY, 23);
        end.set(Calendar.MINUTE, 59);
        int due = 0;
        for (VideoItem v : videos) if (!v.published && v.plannedAt > 0 && v.plannedAt <= end.getTimeInMillis()) due++;
        int streak = Stats.streak(videos);

        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_nodieu);
        if (next == null) {
            rv.setTextViewText(R.id.wTitle, videos.isEmpty() ? "Add your first video" : "Everything is posted \uD83C\uDF89");
            rv.setTextViewText(R.id.wSub, videos.isEmpty() ? "Open Nodieu to get started" : "Nice work!");
        } else {
            rv.setTextViewText(R.id.wTitle, next.title);
            rv.setTextViewText(R.id.wSub, folderName + "  \u00B7  Video " + pos + " of " + count + "  \u00B7  " + VideoItem.STAGES[next.effectiveStage()]);
        }
        rv.setTextViewText(R.id.wDue, due == 0 ? "Nothing due today" : due + (due == 1 ? " video due today" : " videos due today"));
        rv.setTextViewText(R.id.wStreak, "\uD83D\uDD25 " + streak);
        rv.setViewVisibility(R.id.wStreak, streak > 0 ? View.VISIBLE : View.GONE);

        Intent open = new Intent(c, MainActivity.class).setAction(MainActivity.ACTION_UP_NEXT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        rv.setOnClickPendingIntent(R.id.wRoot, PendingIntent.getActivity(c, 3, open, PendingIntent.FLAG_UPDATE_CURRENT));
        m.updateAppWidget(ids, rv);
    }
}
