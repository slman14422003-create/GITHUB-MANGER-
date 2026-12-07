package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Read-only Projects v2: the project list, and a board grouped by the Status field when one is opened. */
public class ProjectsActivity extends HubScreen {
    private String projectId;
    private JSONArray projects = new JSONArray();
    private JSONObject board;

    @Override
    protected int titleRes() {
        return R.string.x_projects;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        projectId = getIntent().getStringExtra("projectId");
        super.onCreate(b);
        String t = getIntent().getStringExtra("projectTitle");
        if (t != null) setSubtitle(t);
    }

    @Override
    protected void fetchData() throws Exception {
        if (projectId == null) projects = api.feat().projects(owner, repo);
        else board = api.feat().projectBoard(projectId);
    }

    @Override
    protected void build() {
        if (projectId == null) {
            if (projects.length() == 0) note(getString(R.string.x_no_projects), R.color.text_secondary);
            for (int i = 0; i < projects.length(); i++) {
                final JSONObject p = projects.optJSONObject(i);
                if (p == null) continue;
                Row r = new Row(R.drawable.ic_grid, true, p.optString("title"), p.optString("shortDescription"),
                        false, true);
                if (p.optBoolean("closed")) r.badge(getString(R.string.x_closed), Ui.color(this, R.color.text_secondary));
                addRow(r, v -> {
                    android.content.Intent in = repoIntent(ProjectsActivity.class);
                    in.putExtra("projectId", p.optString("id"));
                    in.putExtra("projectTitle", p.optString("title"));
                    startActivity(in);
                });
            }
            return;
        }
        if (board == null) {
            note(getString(R.string.nothing_here), R.color.text_secondary);
            return;
        }
        JSONObject items = board.optJSONObject("items");
        JSONArray nodes = items == null ? null : items.optJSONArray("nodes");
        Map<String, List<JSONObject>> cols = new LinkedHashMap<>();
        for (int i = 0; nodes != null && i < nodes.length(); i++) {
            JSONObject it = nodes.optJSONObject(i);
            if (it == null) continue;
            String col = getString(R.string.x_no_status);
            JSONObject fv = it.optJSONObject("fieldValues");
            JSONArray fn = fv == null ? null : fv.optJSONArray("nodes");
            for (int k = 0; fn != null && k < fn.length(); k++) {
                JSONObject v = fn.optJSONObject(k);
                JSONObject f = v == null ? null : v.optJSONObject("field");
                if (f != null && "Status".equals(f.optString("name")) && !v.optString("name").isEmpty()) {
                    col = v.optString("name");
                    break;
                }
            }
            List<JSONObject> l = cols.get(col);
            if (l == null) {
                l = new ArrayList<>();
                cols.put(col, l);
            }
            l.add(it);
        }
        if (cols.isEmpty()) note(getString(R.string.nothing_here), R.color.text_secondary);
        for (Map.Entry<String, List<JSONObject>> e : cols.entrySet()) {
            section(e.getKey() + " · " + e.getValue().size());
            for (JSONObject it : e.getValue()) {
                JSONObject c = it.optJSONObject("content");
                final String url = c == null ? "" : c.optString("url");
                String title = c == null ? "" : c.optString("title");
                if (title.isEmpty()) title = "#" + it.optString("type");
                String sub = c == null ? it.optString("type") : it.optString("type").toLowerCase(java.util.Locale.ROOT)
                        + (c.has("number") ? " #" + c.optInt("number") : "")
                        + (c.optString("state").isEmpty() ? "" : " · " + c.optString("state").toLowerCase(java.util.Locale.ROOT));
                int icon = "PULL_REQUEST".equals(it.optString("type")) ? R.drawable.ic_pr : R.drawable.ic_issue;
                addRow(new Row(icon, false, title, sub, false, !url.isEmpty()), v -> {
                    if (!url.isEmpty()) openUrl(url);
                });
            }
        }
    }
}
