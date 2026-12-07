package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

/** Self-hosted runners with status, removal and registration tokens. */
public class RunnersActivity extends ListScreen {
    @Override
    protected int titleRes() {
        return R.string.x_runners;
    }

    @Override
    protected boolean canAdd() {
        return true;
    }

    @Override
    protected int addDesc() {
        return R.string.x_runner_add;
    }

    @Override
    protected void extraActions() {
        action(btnA2, R.drawable.ic_delete, R.string.x_runner_remove_token, v -> token(true));
    }

    @Override
    protected void onAdd() {
        token(false);
    }

    @Override
    protected String cacheKey() {
        return "runners:" + owner + "/" + repo;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().runners(owner, repo);
    }

    @Override
    protected Row row(JSONObject o) {
        boolean online = "online".equals(o.optString("status"));
        boolean busy = o.optBoolean("busy");
        int col = Ui.color(this, !online ? R.color.text_secondary : busy ? R.color.warn : R.color.ok);
        StringBuilder sub = new StringBuilder(o.optString("os"));
        JSONArray labels = o.optJSONArray("labels");
        for (int i = 0; labels != null && i < labels.length(); i++) {
            String n = labels.optJSONObject(i) == null ? "" : labels.optJSONObject(i).optString("name");
            if (n.isEmpty()) continue;
            sub.append(sub.length() > 0 ? " · " : "").append(n);
        }
        String badge = getString(!online ? R.string.x_offline : busy ? R.string.x_busy : R.string.x_online);
        return new Row(R.drawable.ic_run, false, o.optString("name"), sub.toString(), false, canWrite)
                .tint(col).badge(badge, col);
    }

    @Override
    protected void onItem(final JSONObject o) {
        if (!canWrite) return;
        confirm(o.optString("name"), getString(R.string.x_runner_delete_msg), R.string.delete,
                () -> write(() -> api.feat().deleteRunner(owner, repo, o.optLong("id"))));
    }

    private void token(final boolean remove) {
        if (!requireWrite()) return;
        showProgress(getString(R.string.working));
        bg(() -> {
            final String t;
            try {
                t = api.feat().runnerToken(owner, repo, remove);
            } catch (Exception e) {
                post(this::hideProgress);
                throw e;
            }
            post(() -> {
                hideProgress();
                new Dlg(this).setTitle(remove ? R.string.x_runner_remove_token : R.string.x_runner_add)
                        .setMessage(t + "\n\n" + getString(R.string.x_token_note))
                        .setPositiveButton(R.string.x_copy, (d, w) -> copyToken(t))
                        .setNegativeButton(R.string.close, null).show();
            });
        });
    }

    private void copyToken(String t) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm == null) return;
        android.content.ClipData clip = android.content.ClipData.newPlainText("token", t);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            android.os.PersistableBundle pb = new android.os.PersistableBundle();
            pb.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(pb);
        }
        cm.setPrimaryClip(clip);
        toast(R.string.copied);
    }
}
