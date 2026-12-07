package com.ghmanager.app;

import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Webhooks: list, create, delete, ping, deliveries with redeliver. */
public class WebhooksActivity extends ListScreen {
    private static final String[] EVENTS = {"push", "pull_request", "issues", "issue_comment", "release",
            "workflow_run", "create", "delete"};

    @Override
    protected int titleRes() {
        return R.string.x_webhooks;
    }

    @Override
    protected boolean canAdd() {
        return true;
    }

    @Override
    protected String cacheKey() {
        return "hooks:" + owner + "/" + repo;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().hooks(owner, repo);
    }

    @Override
    protected Row row(JSONObject o) {
        JSONObject cfg = o.optJSONObject("config");
        String url = cfg == null ? "" : cfg.optString("url");
        JSONArray ev = o.optJSONArray("events");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; ev != null && i < ev.length(); i++) sb.append(i > 0 ? ", " : "").append(ev.optString(i));
        boolean active = o.optBoolean("active");
        int col = Ui.color(this, active ? R.color.ok : R.color.text_secondary);
        JSONObject last = o.optJSONObject("last_response");
        String code = last == null || last.isNull("code") ? "" : " · " + last.optInt("code");
        return new Row(R.drawable.ic_bolt, false, url, sb + code, false, true).tint(col)
                .badge(getString(active ? R.string.x_active : R.string.x_inactive), col);
    }

    @Override
    protected void onItem(final JSONObject o) {
        final long id = o.optLong("id");
        final boolean active = o.optBoolean("active");
        String[] items = {getString(R.string.x_deliveries), getString(R.string.x_ping),
                getString(active ? R.string.disable : R.string.enable), getString(R.string.delete)};
        JSONObject cfg = o.optJSONObject("config");
        choose(cfg == null ? "#" + id : cfg.optString("url"), items, (d, which) -> {
            if (which == 0) {
                deliveries(id);
                return;
            }
            if (!requireWrite()) return;
            if (which == 1) write(() -> api.feat().pingHook(owner, repo, id));
            else if (which == 2) write(() -> api.feat().setHookActive(owner, repo, id, !active));
            else confirm(getString(R.string.delete), getString(R.string.x_hook_delete_msg), R.string.delete,
                    () -> write(() -> api.feat().deleteHook(owner, repo, id)));
        });
    }

    private void deliveries(final long hookId) {
        showProgress(getString(R.string.working));
        bg(() -> {
            final JSONArray a;
            try {
                a = api.feat().hookDeliveries(owner, repo, hookId);
            } catch (Exception e) {
                post(this::hideProgress);
                throw e;
            }
            post(() -> {
                hideProgress();
                if (a.length() == 0) {
                    toast(R.string.nothing_here);
                    return;
                }
                final String[] labels = new String[a.length()];
                for (int i = 0; i < labels.length; i++) {
                    JSONObject x = a.optJSONObject(i);
                    labels[i] = x.optInt("status_code") + " · " + x.optString("event") + " · "
                            + Fmt.ago(x.optString("delivered_at"));
                }
                choose(getString(R.string.x_deliveries), labels, (d, which) -> {
                    if (!requireWrite()) return;
                    final long did = a.optJSONObject(which).optLong("id");
                    confirm(labels[which], getString(R.string.x_redeliver_msg), R.string.x_redeliver,
                            () -> write(() -> api.feat().redeliver(owner, repo, hookId, did)));
                });
            });
        });
    }

    @Override
    protected void onAdd() {
        if (!requireWrite()) return;
        LinearLayout box = Ui.box(this);
        final EditText url = Ui.edit(this, getString(R.string.x_hook_url), "https://");
        url.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        final EditText secret = Ui.edit(this, getString(R.string.x_hook_secret), null);
        box.addView(url);
        box.addView(secret);
        final List<CheckBox> checks = new ArrayList<>();
        for (String e : EVENTS) {
            CheckBox c = Ui.check(this, e, "push".equals(e));
            checks.add(c);
            box.addView(c);
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);
        new Dlg(this).setTitle(R.string.x_hook_new).setView(sv)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String u = url.getText().toString().trim();
                    final List<String> ev = new ArrayList<>();
                    for (int i = 0; i < EVENTS.length; i++) if (checks.get(i).isChecked()) ev.add(EVENTS[i]);
                    if (!SafeUrl.https(u) || ev.isEmpty()) {
                        Dlg.stay(d);
                        toast(R.string.x_hook_https);
                        return;
                    }
                    final String sec = secret.getText().toString();
                    write(() -> api.feat().createHook(owner, repo, u, sec, ev, true));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
