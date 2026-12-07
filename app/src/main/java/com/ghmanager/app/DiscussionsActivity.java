package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

/** Repository discussions. */
public class DiscussionsActivity extends ListScreen {
    @Override
    protected int titleRes() {
        return R.string.x_discussions;
    }

    @Override
    protected String cacheKey() {
        return "discussions:" + owner + "/" + repo;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().discussions(owner, repo);
    }

    @Override
    protected Row row(JSONObject o) {
        JSONObject cat = o.optJSONObject("category");
        JSONObject au = o.optJSONObject("author");
        JSONObject cm = o.optJSONObject("comments");
        StringBuilder sub = new StringBuilder();
        if (cat != null) sub.append(cat.optString("emoji")).append(' ').append(cat.optString("name"));
        if (au != null) sub.append(" · ").append(au.optString("login"));
        sub.append(" · ").append(cm == null ? 0 : cm.optInt("totalCount"));
        Row r = new Row(R.drawable.ic_issue, false, o.optString("title"), sub.toString(), false, true);
        if (o.optBoolean("isAnswered")) r.badge(getString(R.string.x_answered), Ui.color(this, R.color.ok));
        return r;
    }

    @Override
    protected void onItem(JSONObject o) {
        android.content.Intent i = repoIntent(DiscussionDetailActivity.class);
        i.putExtra("number", o.optLong("number"));
        startActivity(i);
    }
}
