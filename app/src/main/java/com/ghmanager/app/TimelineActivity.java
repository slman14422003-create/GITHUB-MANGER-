package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

/** Timeline events of an issue or pull request. */
public class TimelineActivity extends ListScreen {
    private long number;

    @Override
    protected int titleRes() {
        return R.string.x_timeline;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        number = getIntent().getLongExtra("number", 0);
        super.onCreate(b);
        setSubtitle("#" + number);
    }

    @Override
    protected String cacheKey() {
        return "timeline:" + owner + "/" + repo + ":" + number;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().timeline(owner, repo, number);
    }

    @Override
    protected Row row(JSONObject o) {
        String ev = o.optString("event");
        JSONObject actor = o.optJSONObject("actor");
        if (actor == null) actor = o.optJSONObject("user");
        if (actor == null) actor = o.optJSONObject("author");
        String who = actor == null ? "" : actor.optString("login");
        StringBuilder t = new StringBuilder(ev.replace('_', ' '));
        JSONObject label = o.optJSONObject("label");
        if (label != null) t.append(": ").append(label.optString("name"));
        JSONObject asg = o.optJSONObject("assignee");
        if (asg != null) t.append(": ").append(asg.optString("login"));
        JSONObject ms = o.optJSONObject("milestone");
        if (ms != null) t.append(": ").append(ms.optString("title"));
        JSONObject ren = o.optJSONObject("rename");
        if (ren != null) t.append(": ").append(ren.optString("from")).append(" → ").append(ren.optString("to"));
        if ("commented".equals(ev)) t.append(": ").append(Fmt.firstLine(o.optString("body")));
        if ("committed".equals(ev)) t.append(": ").append(Fmt.firstLine(o.optString("message")));
        if ("reviewed".equals(ev)) t.append(": ").append(o.optString("state").toLowerCase(java.util.Locale.ROOT));
        String when = Fmt.ago(Fmt.s(o, o.has("created_at") ? "created_at" : "submitted_at"));
        String sub = (who.isEmpty() ? "" : who) + (when.isEmpty() ? "" : (who.isEmpty() ? "" : " · ") + when);
        int icon = R.drawable.ic_history;
        if (ev.contains("label")) icon = R.drawable.ic_tag;
        else if (ev.contains("commit")) icon = R.drawable.ic_commit;
        else if (ev.contains("comment") || ev.contains("review")) icon = R.drawable.ic_issue;
        else if (ev.contains("merge")) icon = R.drawable.ic_merge;
        else if (ev.contains("assign")) icon = R.drawable.ic_user;
        else if (ev.contains("lock")) icon = R.drawable.ic_lock;
        return new Row(icon, false, t.toString(), sub, false, false);
    }
}
