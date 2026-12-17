package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

public class DeploymentsActivity extends ListScreen {
    @Override
    protected int titleRes() {
        return R.string.dpl_title;
    }

    @Override
    protected String cacheKey() {
        return "deploys:" + owner + "/" + repo;
    }

    @Override
    protected int emptyRes() {
        return R.string.dpl_none;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        JSONArray list = api.feat().deployments(owner, repo);
        JSONArray out = new JSONArray();
        for (int i = 0; i < list.length(); i++) {
            JSONObject d = list.optJSONObject(i);
            if (d == null) continue;
            String state = "";
            if (i < 12) {
                try {
                    state = api.feat().deploymentState(owner, repo, d.optLong("id"));
                } catch (Exception ignored) {
                }
            }
            d.put("_state", state);
            out.put(d);
        }
        return out;
    }

    private String stateLabel(String s) {
        switch (s) {
            case "success":
                return getString(R.string.dpl_success);
            case "failure":
                return getString(R.string.dpl_failure);
            case "error":
                return getString(R.string.dpl_error);
            case "inactive":
                return getString(R.string.dpl_inactive);
            case "in_progress":
                return getString(R.string.dpl_in_progress);
            case "queued":
                return getString(R.string.dpl_queued);
            case "pending":
                return getString(R.string.dpl_pending);
            default:
                return "";
        }
    }

    private int stateColor(String s) {
        if ("success".equals(s)) return Ui.color(this, R.color.ok);
        if ("failure".equals(s) || "error".equals(s)) return Ui.color(this, R.color.bad);
        if ("inactive".equals(s)) return Ui.color(this, R.color.text_secondary);
        return Ui.color(this, R.color.warn);
    }

    @Override
    protected Row row(JSONObject o) {
        String env = o.optString("environment");
        String ref = o.optString("ref");
        JSONObject who = o.optJSONObject("creator");
        String sub = Fmt.shortSha(o.optString("sha")) + " · " + Fmt.ago(o.optString("created_at"))
                + (who == null || who.optString("login").isEmpty() ? "" : " · " + who.optString("login"));
        String state = o.optString("_state");
        Row r = new Row(R.drawable.ic_clock, true, env.isEmpty() ? ref : env + " · " + ref, sub, false, false);
        String label = stateLabel(state);
        if (label.isEmpty()) return r;
        return r.badge(label, stateColor(state)).tint(stateColor(state));
    }
}
