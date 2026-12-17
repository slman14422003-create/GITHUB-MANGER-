package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

public class CommunityActivity extends ListScreen {
    private static final String[] FILES = {"readme", "license", "contributing", "code_of_conduct", "issue_template", "pull_request_template"};

    @Override
    protected int titleRes() {
        return R.string.hl_title;
    }

    @Override
    protected String cacheKey() {
        return "community:" + owner + "/" + repo;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        JSONObject p = api.feat().communityProfile(owner, repo);
        JSONArray out = new JSONArray();
        out.put(new JSONObject().put("_t", "pct").put("v", p.optInt("health_percentage")));
        String desc = p.optString("description");
        boolean hasDesc = !desc.isEmpty() && !"null".equals(desc);
        out.put(new JSONObject().put("_t", "f").put("k", "description").put("ok", hasDesc).put("url", ""));
        JSONObject files = p.optJSONObject("files");
        for (String k : FILES) {
            JSONObject f = files == null ? null : files.optJSONObject(k);
            String url = f == null ? "" : f.optString("html_url");
            if ("null".equals(url)) url = "";
            out.put(new JSONObject().put("_t", "f").put("k", k).put("ok", f != null).put("url", url));
        }
        return out;
    }

    private String label(String k) {
        switch (k) {
            case "description":
                return getString(R.string.hl_description);
            case "readme":
                return getString(R.string.hl_readme);
            case "license":
                return getString(R.string.hl_license);
            case "contributing":
                return getString(R.string.hl_contributing);
            case "code_of_conduct":
                return getString(R.string.hl_conduct);
            case "issue_template":
                return getString(R.string.hl_issue_tpl);
            default:
                return getString(R.string.hl_pr_tpl);
        }
    }

    @Override
    protected Row row(JSONObject o) {
        int ok = Ui.color(this, R.color.ok);
        int warn = Ui.color(this, R.color.warn);
        if ("pct".equals(o.optString("_t"))) {
            int v = o.optInt("v");
            return new Row(R.drawable.ic_check_circle, true, getString(R.string.hl_health), v + "%", false, false)
                    .tint(v >= 80 ? ok : warn);
        }
        boolean present = o.optBoolean("ok");
        boolean open = present && !o.optString("url").isEmpty();
        Row r = new Row(present ? R.drawable.ic_check_circle : R.drawable.ic_cancel, true, label(o.optString("k")), null, false, open);
        return r.badge(getString(present ? R.string.hl_present : R.string.hl_missing), present ? ok : warn).tint(present ? ok : warn);
    }

    @Override
    protected void onItem(JSONObject o) {
        if (!"f".equals(o.optString("_t"))) return;
        String url = o.optString("url");
        if (!url.isEmpty()) openUrl(url);
        else if (!o.optBoolean("ok")) openUrl("https://github.com/" + owner + "/" + repo + "/community");
    }
}
