package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

/** Check runs and commit statuses of one commit (or the head of a pull request). */
public class ChecksActivity extends ListScreen {
    private String sha;

    @Override
    protected int titleRes() {
        return R.string.x_checks;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        sha = getIntent().getStringExtra("sha");
        super.onCreate(b);
        setSubtitle(Fmt.shortSha(sha));
    }

    @Override
    protected String cacheKey() {
        return "checks:" + owner + "/" + repo + ":" + sha;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        JSONArray out = new JSONArray();
        JSONArray runs = api.feat().checkRuns(owner, repo, sha);
        for (int i = 0; i < runs.length(); i++) {
            JSONObject r = runs.getJSONObject(i);
            r.put("_kind", "run");
            out.put(r);
        }
        JSONObject st = api.feat().combinedStatus(owner, repo, sha);
        JSONArray ss = st.optJSONArray("statuses");
        for (int i = 0; ss != null && i < ss.length(); i++) {
            JSONObject s = ss.getJSONObject(i);
            s.put("_kind", "status");
            out.put(s);
        }
        return out;
    }

    @Override
    protected Row row(JSONObject o) {
        boolean run = "run".equals(o.optString("_kind"));
        int state = run ? ChecksSummary.runState(o) : ChecksSummary.statusState(o.optString("state"));
        String title = run ? o.optString("name") : o.optString("context");
        StringBuilder sub = new StringBuilder();
        JSONObject app = o.optJSONObject("app");
        if (run && app != null) sub.append(app.optString("name"));
        String desc = run ? "" : o.optString("description");
        if (!desc.isEmpty()) sub.append(desc);
        if (run) {
            long s = Fmt.parse(Fmt.s(o, "started_at"));
            long e = Fmt.parse(Fmt.s(o, "completed_at"));
            if (s > 0 && e > s) sub.append(sub.length() > 0 ? " · " : "").append(Fmt.duration(e - s));
        }
        int col = Ui.color(this, state == ChecksSummary.OK ? R.color.ok : state == ChecksSummary.FAIL ? R.color.bad
                : state == ChecksSummary.PENDING ? R.color.warn : R.color.text_secondary);
        Row r = new Row(run ? R.drawable.ic_run : R.drawable.ic_status, false, title, sub.toString(), false,
                !(run ? o.optString("html_url") : o.optString("target_url")).isEmpty()).tint(col);
        String label = run && !"completed".equals(o.optString("status"))
                ? o.optString("status").replace('_', ' ')
                : (run ? o.optString("conclusion") : o.optString("state"));
        if (!label.isEmpty() && !"null".equals(label)) r.badge(label.replace('_', ' '), col);
        return r;
    }

    @Override
    protected void onItem(JSONObject o) {
        boolean run = "run".equals(o.optString("_kind"));
        String url = run ? o.optString("details_url", o.optString("html_url")) : o.optString("target_url");
        if (!url.isEmpty()) openUrl(url);
    }
}
