package com.ghmanager.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Shortcuts {
    private Shortcuts() {
    }

    private static final String K_LAST = "sc_last";
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("gh", Context.MODE_PRIVATE);
    }

    static void touchRepo(Context c, String owner, String repo, String branch) {
        if (owner == null || repo == null || owner.isEmpty() || repo.isEmpty()) return;
        String b = branch == null || branch.isEmpty() ? "main" : branch;
        sp(c).edit().putString(K_LAST, owner + "/" + repo + "@" + b).apply();
        refresh(c);
    }

    static void refresh(Context c) {
        final Context app = c.getApplicationContext();
        POOL.execute(() -> {
            try {
                apply(app);
            } catch (Exception ignored) {
            }
        });
    }

    static void clear(Context c) {
        final Context app = c.getApplicationContext();
        sp(app).edit().remove(K_LAST).apply();
        POOL.execute(() -> {
            try {
                ShortcutManagerCompat.removeAllDynamicShortcuts(app);
            } catch (Exception ignored) {
            }
        });
    }

    private static void apply(Context c) {
        if (Accounts.active(c) == null) {
            ShortcutManagerCompat.removeAllDynamicShortcuts(c);
            return;
        }
        List<ShortcutInfoCompat> list = new ArrayList<>();
        int max = Math.max(1, Math.min(4, ShortcutManagerCompat.getMaxShortcutCountPerActivity(c) - 2));
        String last = sp(c).getString(K_LAST, "");
        int at = last.indexOf('@');
        int cut = last.indexOf('/');
        if (cut > 0 && at > cut) {
            String o = last.substring(0, cut);
            String r = last.substring(cut + 1, at);
            String b = last.substring(at + 1);
            Intent open = new Intent(Intent.ACTION_VIEW).setClass(c, RepoHomeActivity.class)
                    .putExtra("owner", o).putExtra("repo", r).putExtra("branch", b);
            list.add(build(c, "dyn_last", c.getString(R.string.sc_last_repo), o + "/" + r, R.drawable.ic_repo, open, 0));
            Intent issue = new Intent(Intent.ACTION_VIEW).setClass(c, IssuesActivity.class)
                    .putExtra("owner", o).putExtra("repo", r).putExtra("branch", b).putExtra("new", true);
            list.add(build(c, "dyn_issue", c.getString(R.string.sc_new_issue), c.getString(R.string.sc_new_issue_long, o + "/" + r), R.drawable.ic_issue, issue, 1));
        }
        List<PinnedWorkflows.Item> pins = PinnedWorkflows.all(c);
        if (!pins.isEmpty()) {
            PinnedWorkflows.Item p = pins.get(pins.size() - 1);
            Intent run = new Intent(Intent.ACTION_VIEW).setClass(c, ActionsActivity.class)
                    .putExtra("owner", p.owner).putExtra("repo", p.repo).putExtra("workflowId", p.id).putExtra("workflowName", p.name);
            String label = p.name.isEmpty() ? c.getString(R.string.sc_run) : p.name;
            list.add(build(c, "dyn_run", label, c.getString(R.string.sc_run_long, p.full()), R.drawable.ic_run, run, 2));
        }
        while (list.size() > max) list.remove(list.size() - 1);
        ShortcutManagerCompat.setDynamicShortcuts(c, list);
    }

    private static ShortcutInfoCompat build(Context c, String id, String label, String longLabel, int icon, Intent i, int rank) {
        String s = label.length() > 24 ? label.substring(0, 24) : label;
        return new ShortcutInfoCompat.Builder(c, id)
                .setShortLabel(s)
                .setLongLabel(longLabel)
                .setIcon(bitmap(c, icon))
                .setIntent(i)
                .setRank(rank)
                .build();
    }

    private static IconCompat bitmap(Context c, int res) {
        int size = Ui.dp(c, 48);
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Ui.color(c, R.color.accent));
        cv.drawCircle(size / 2f, size / 2f, size / 2f, p);
        Drawable d = AppCompatResources.getDrawable(c, res);
        if (d != null) {
            d = d.mutate();
            d.setTint(Color.WHITE);
            int pad = size / 4;
            d.setBounds(pad, pad, size - pad, size - pad);
            d.draw(cv);
        }
        return IconCompat.createWithBitmap(b);
    }
}
