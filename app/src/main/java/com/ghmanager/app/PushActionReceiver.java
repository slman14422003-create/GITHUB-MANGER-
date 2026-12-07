package com.ghmanager.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;

public class PushActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context c, Intent i) {
        if (i == null || i.getAction() == null) return;
        final String act = i.getAction();
        final String owner = i.getStringExtra("owner");
        final String repo = i.getStringExtra("repo");
        final long runId = i.getLongExtra("runId", 0);
        final long number = i.getLongExtra("number", 0);
        final int nid = i.getIntExtra("nid", 0);
        final String url = i.getStringExtra("url");
        if (owner == null || repo == null || !PushRules.validRepo(owner + "/" + repo) || Accounts.active(c) == null) return;
        boolean enabled = Verify.enabled(c);
        boolean covered = PushHandler.ACT_MERGE.equals(act) ? Verify.required(c, Verify.MERGE)
                : PushHandler.ACT_RERUN.equals(act) ? Verify.required(c, Verify.ACTIONS) : false;
        if (PushRules.needsApp(act, enabled, covered)) {
            Intent open = DeepLinks.forUrl(c, url);
            if (open == null) open = new Intent(c, RepoHomeActivity.class).putExtra("owner", owner).putExtra("repo", repo).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(open);
            return;
        }
        final Context app = c.getApplicationContext();
        final PendingResult pr = goAsync();
        new Thread(() -> {
            boolean ok = false;
            try {
                GitHubApi api = new GitHubApi(app);
                if (PushHandler.ACT_RERUN.equals(act) && runId > 0) api.rerunRun(owner, repo, runId);
                else if (PushHandler.ACT_APPROVE.equals(act) && number > 0) api.createReview(owner, repo, number, "APPROVE", "");
                else if (PushHandler.ACT_MERGE.equals(act) && number > 0) api.mergePull(owner, repo, number, "merge");
                else if (PushHandler.ACT_READ.equals(act) && number > 0) {
                    String kindPath = url != null && url.contains("/pull/") ? "pulls" : "issues";
                    api.ext().markReadBySubject("https://api.github.com/repos/" + owner + "/" + repo + "/" + kindPath + "/" + number);
                }
                ok = true;
            } catch (Exception ignored) {
            }
            final boolean fok = ok;
            new Handler(Looper.getMainLooper()).post(() -> {
                Toast.makeText(app, fok ? R.string.pu_done : R.string.pu_failed, Toast.LENGTH_SHORT).show();
                if (fok) NotificationManagerCompat.from(app).cancel(nid);
            });
            pr.finish();
        }).start();
    }
}
