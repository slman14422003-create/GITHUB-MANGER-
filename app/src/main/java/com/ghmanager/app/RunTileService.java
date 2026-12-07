package com.ghmanager.app;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import org.json.JSONObject;

public class RunTileService extends TileService {
    static final String K_REPO = "tile_repo";
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Intent target;

    static String repo(Context c) {
        return c.getApplicationContext().getSharedPreferences("gh", Context.MODE_PRIVATE).getString(K_REPO, "");
    }

    static void setRepo(Context c, String full) {
        SharedPreferences.Editor e = c.getApplicationContext().getSharedPreferences("gh", Context.MODE_PRIVATE).edit();
        if (full == null || full.isEmpty()) e.remove(K_REPO);
        else e.putString(K_REPO, full);
        e.apply();
        try {
            TileService.requestListeningState(c.getApplicationContext(), new android.content.ComponentName(c.getApplicationContext(), RunTileService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onStartListening() {
        super.onStartListening();
        final Tile t = getQsTile();
        if (t == null) return;
        final String full = repo(this);
        int cut = full.indexOf('/');
        if (cut <= 0 || Accounts.active(this) == null) {
            target = new Intent(this, RunTileConfigActivity.class);
            paint(t, getString(R.string.tl_label), getString(R.string.tl_none), Tile.STATE_INACTIVE);
            return;
        }
        final String o = full.substring(0, cut);
        final String r = full.substring(cut + 1);
        paint(t, full, "…", Tile.STATE_INACTIVE);
        final Context app = getApplicationContext();
        new Thread(() -> {
            String sub;
            int state;
            Intent open = new Intent(app, RepoHomeActivity.class).putExtra("owner", o).putExtra("repo", r);
            try {
                JSONObject run = new GitHubApi(app).ext().latestRun(o, r);
                if (run == null) {
                    sub = app.getString(R.string.tl_no_runs);
                    state = Tile.STATE_INACTIVE;
                } else {
                    String st = run.optString("status");
                    String cn = run.optString("conclusion");
                    sub = Status.label(st, cn);
                    state = "success".equals(cn) || Status.isActive(st) ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE;
                    open = new Intent(app, RunDetailActivity.class).putExtra("owner", o).putExtra("repo", r).putExtra("runId", run.optLong("id"));
                }
            } catch (Exception e) {
                sub = app.getString(R.string.tl_error);
                state = Tile.STATE_INACTIVE;
            }
            final String fs = sub;
            final int fst = state;
            target = open;
            main.post(() -> paint(t, full, fs, fst));
        }).start();
    }

    private void paint(Tile t, String label, String sub, int state) {
        t.setLabel(label);
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(sub);
        t.setIcon(Icon.createWithResource(this, R.drawable.ic_run));
        t.setState(state);
        t.updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        Intent i = target;
        if (i == null) i = new Intent(this, RunTileConfigActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            PendingIntent pi = PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            startActivityAndCollapse(pi);
        } else {
            startActivityAndCollapse(i);
        }
    }
}
