package com.ghmanager.app;

import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Deployment environments and workflow runs waiting for approval. */
public class EnvironmentsActivity extends ListScreen {
    @Override
    protected int titleRes() {
        return R.string.x_environments;
    }

    @Override
    protected String cacheKey() {
        return "envs:" + owner + "/" + repo;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        JSONArray out = new JSONArray();
        JSONArray runs = new JSONArray();
        try {
            runs = api.feat().waitingRuns(owner, repo);
        } catch (Exception ignored) {
        }
        for (int i = 0; i < runs.length() && i < 10; i++) {
            JSONObject r = runs.getJSONObject(i);
            JSONArray pend = new JSONArray();
            try {
                pend = api.feat().pendingDeployments(owner, repo, r.optLong("id"));
            } catch (Exception ignored) {
            }
            if (pend.length() == 0) continue;
            r.put("_kind", "wait");
            r.put("_pending", pend);
            out.put(r);
        }
        JSONArray envs = api.feat().environments(owner, repo);
        for (int i = 0; i < envs.length(); i++) {
            JSONObject e = envs.getJSONObject(i);
            e.put("_kind", "env");
            out.put(e);
        }
        return out;
    }

    @Override
    protected Row row(JSONObject o) {
        if ("wait".equals(o.optString("_kind"))) {
            JSONArray p = o.optJSONArray("_pending");
            StringBuilder envs = new StringBuilder();
            for (int i = 0; p != null && i < p.length(); i++) {
                JSONObject e = p.optJSONObject(i).optJSONObject("environment");
                if (e == null) continue;
                if (envs.length() > 0) envs.append(", ");
                envs.append(e.optString("name"));
            }
            String title = o.optString("display_title", o.optString("name"));
            return new Row(R.drawable.ic_clock, false, title, envs + " · #" + o.optInt("run_number"), false, true)
                    .tint(Ui.color(this, R.color.warn)).badge(getString(R.string.x_waiting), Ui.color(this, R.color.warn));
        }
        JSONArray rules = o.optJSONArray("protection_rules");
        StringBuilder sub = new StringBuilder();
        for (int i = 0; rules != null && i < rules.length(); i++) {
            if (sub.length() > 0) sub.append(" · ");
            sub.append(rules.optJSONObject(i).optString("type").replace('_', ' '));
        }
        return new Row(R.drawable.ic_package, true, o.optString("name"), sub.length() == 0 ? null : sub.toString(),
                false, !o.optString("html_url").isEmpty());
    }

    @Override
    protected void onItem(JSONObject o) {
        if ("wait".equals(o.optString("_kind"))) {
            review(o);
        } else if (!o.optString("html_url").isEmpty()) {
            openUrl(o.optString("html_url"));
        }
    }

    private void review(final JSONObject run) {
        final long runId = run.optLong("id");
        JSONArray p = run.optJSONArray("_pending");
        final List<Long> ids = new ArrayList<>();
        StringBuilder names = new StringBuilder();
        boolean any = false;
        for (int i = 0; p != null && i < p.length(); i++) {
            JSONObject pd = p.optJSONObject(i);
            JSONObject e = pd.optJSONObject("environment");
            if (e == null) continue;
            if (names.length() > 0) names.append(", ");
            names.append(e.optString("name"));
            if (pd.optBoolean("current_user_can_approve")) {
                ids.add(e.optLong("id"));
                any = true;
            }
        }
        if (!any) {
            info(run.optString("display_title", run.optString("name")), getString(R.string.x_cannot_review));
            return;
        }
        LinearLayout box = Ui.box(this);
        box.addView(Ui.body(this, names.toString(), 14, R.color.text_secondary));
        final EditText comment = Ui.edit(this, getString(R.string.x_comment), null);
        box.addView(comment);
        new Dlg(this).setTitle(run.optString("display_title", run.optString("name"))).setView(box)
                .setPositiveButton(R.string.x_approve, (x, w) -> decide(runId, ids, true, comment.getText().toString().trim()))
                .setNeutralButton(R.string.x_reject, (x, w) -> decide(runId, ids, false, comment.getText().toString().trim()))
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void decide(final long runId, final List<Long> ids, final boolean approve, final String comment) {
        if (!requireWrite()) return;
        write(() -> api.feat().reviewDeployments(owner, repo, runId, ids, approve, comment));
    }
}
