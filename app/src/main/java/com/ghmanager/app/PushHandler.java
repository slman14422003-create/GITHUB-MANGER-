package com.ghmanager.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.service.notification.StatusBarNotification;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import org.json.JSONObject;

import java.util.Calendar;

final class PushHandler {
    private PushHandler() {
    }

    static final String CHANNEL = "push_events";
    static final String ACT_RERUN = "rerun";
    static final String ACT_APPROVE = "approve";
    static final String ACT_MERGE = "merge";
    static final String ACT_READ = "markread";

    static void handle(Context c, String sealed) {
        if (sealed == null || !PushClient.on(c)) return;
        byte[] key = PushClient.key(c, false);
        if (key == null) return;
        try {
            String json = PushCrypto.open(key, sealed.trim());
            JSONObject o = new JSONObject(json);
            if (o.optInt("v") != 1) return;
            String kind = o.optString("kind");
            String repo = o.optString("repo");
            if (!PushRules.validRepo(repo)) return;
            if (!PushRules.wanted(kind, PushClient.sp(c).getString(PushClient.K_EVENTS, ""), repo, PushClient.sp(c).getString(PushClient.K_REPOS, ""))) return;
            show(c, o, kind, repo);
        } catch (Exception ignored) {
        }
    }

    private static boolean quiet(Context c) {
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        return PushRules.inQuiet(PushClient.sp(c).getBoolean(PushClient.K_QON, false), PushClient.sp(c).getInt(PushClient.K_QFROM, 22 * 60),
                PushClient.sp(c).getInt(PushClient.K_QTO, 7 * 60), minute);
    }

    private static PendingIntent activity(Context c, int code, Intent i) {
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static NotificationCompat.Action action(Context c, int code, String act, String label, JSONObject o, String repo, int nid) {
        int cut = repo.indexOf('/');
        Intent i = new Intent(c, PushActionReceiver.class).setAction(act)
                .putExtra("owner", repo.substring(0, cut)).putExtra("repo", repo.substring(cut + 1))
                .putExtra("runId", o.optLong("runId")).putExtra("number", (long) o.optInt("number")).putExtra("nid", nid)
                .putExtra("url", o.optString("url"));
        PendingIntent pi = PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Action.Builder(R.drawable.ic_check, label, pi).build();
    }

    private static void show(Context c, JSONObject o, String kind, String repo) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, c.getString(R.string.pu_channel), NotificationManager.IMPORTANCE_DEFAULT));
        }
        String url = o.optString("url");
        Intent open = DeepLinks.forUrl(c, url);
        if (open == null) {
            int cut = repo.indexOf('/');
            open = new Intent(c, RepoHomeActivity.class).putExtra("owner", repo.substring(0, cut)).putExtra("repo", repo.substring(cut + 1))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        int nid = (repo + "|" + kind + "|" + o.optLong("runId") + "|" + o.optInt("number")).hashCode();
        boolean group = PushClient.sp(c).getBoolean(PushClient.K_GROUP, true);
        boolean wear = PushClient.sp(c).getBoolean(PushClient.K_WEAR, true);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(kind.equals("run_fail") ? R.drawable.ic_cancel : R.drawable.ic_bell)
                .setContentTitle(o.optString("title"))
                .setContentText(o.optString("body"))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(o.optString("body")))
                .setContentIntent(activity(c, nid, open))
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setWhen(o.optLong("ts", System.currentTimeMillis()))
                .setShowWhen(true);
        if (quiet(c)) b.setSilent(true);
        if (group) b.setGroup("gh_" + repo);
        NotificationCompat.WearableExtender w = new NotificationCompat.WearableExtender();
        java.util.List<NotificationCompat.Action> acts = new java.util.ArrayList<>();
        if (kind.equals("run_fail") && o.optLong("runId") > 0) acts.add(action(c, nid + 1, ACT_RERUN, c.getString(R.string.pu_a_rerun), o, repo, nid));
        if ((kind.equals("pr_opened") || kind.equals("pr_review")) && o.optInt("number") > 0) {
            acts.add(action(c, nid + 2, ACT_APPROVE, c.getString(R.string.pu_a_approve), o, repo, nid));
            acts.add(action(c, nid + 3, ACT_MERGE, c.getString(R.string.pu_a_merge), o, repo, nid));
        }
        if ((kind.startsWith("pr_") || kind.startsWith("issue_")) && o.optInt("number") > 0) {
            acts.add(action(c, nid + 4, ACT_READ, c.getString(R.string.pu_a_read), o, repo, nid));
        }
        for (NotificationCompat.Action a : acts) {
            b.addAction(a);
            if (wear) w.addAction(a);
        }
        if (wear) b.extend(w);
        else b.setLocalOnly(true);
        try {
            NotificationManagerCompat nm = NotificationManagerCompat.from(c);
            nm.notify(nid, b.build());
            if (group) summary(c, repo, wear, nm);
        } catch (SecurityException ignored) {
        }
    }

    private static void summary(Context c, String repo, boolean wear, NotificationManagerCompat nm) {
        NotificationCompat.InboxStyle in = new NotificationCompat.InboxStyle();
        int count = 0;
        NotificationManager sys = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (sys != null && Build.VERSION.SDK_INT >= 23) {
            for (StatusBarNotification n : sys.getActiveNotifications()) {
                Notification x = n.getNotification();
                if (x == null || !("gh_" + repo).equals(x.getGroup()) || (x.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                CharSequence t = x.extras.getCharSequence(Notification.EXTRA_TITLE);
                if (t != null && count < 5) in.addLine(t);
                count++;
            }
        }
        int cut = repo.indexOf('/');
        Intent home = new Intent(c, RepoHomeActivity.class).putExtra("owner", repo.substring(0, cut)).putExtra("repo", repo.substring(cut + 1))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        NotificationCompat.Builder s = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(repo)
                .setContentText(String.valueOf(count))
                .setStyle(in.setBigContentTitle(repo))
                .setGroup("gh_" + repo)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(activity(c, repo.hashCode(), home));
        if (!wear) s.setLocalOnly(true);
        nm.notify(repo.hashCode() ^ 0x5000, s.build());
    }
}
