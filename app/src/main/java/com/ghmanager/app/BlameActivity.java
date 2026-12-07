package com.ghmanager.app;

import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONObject;

/** Git blame of one file: every range of lines with the commit that last changed it. */
public class BlameActivity extends ListScreen {
    private String path;
    private String ref;
    private String[] lines = new String[0];

    @Override
    protected int titleRes() {
        return R.string.x_blame;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        path = getIntent().getStringExtra("path");
        ref = getIntent().getStringExtra("ref");
        super.onCreate(b);
        if (ref == null || ref.isEmpty()) ref = branch;
        setSubtitle(path);
    }

    @Override
    protected String cacheKey() {
        return "blame:" + owner + "/" + repo + ":" + (ref == null ? branch : ref) + ":" + path;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        String r = ref == null || ref.isEmpty() ? branch : ref;
        try {
            byte[] data = api.getFileBytes(owner, repo, path, r, 1024 * 1024);
            lines = new String(data, java.nio.charset.StandardCharsets.UTF_8).split("\n", -1);
        } catch (Exception ignored) {
            lines = new String[0];
        }
        return api.feat().blame(owner, repo, r, path);
    }

    @Override
    protected Row row(JSONObject o) {
        JSONObject c = o.optJSONObject("commit");
        int from = o.optInt("startingLine");
        int to = o.optInt("endingLine");
        String head = c == null ? "" : c.optString("messageHeadline");
        JSONObject au = c == null ? null : c.optJSONObject("author");
        String who = "";
        if (au != null) {
            JSONObject u = au.optJSONObject("user");
            who = u != null ? u.optString("login") : au.optString("name");
        }
        String when = c == null ? "" : Fmt.ago(c.optString("committedDate"));
        StringBuilder sub = new StringBuilder("L").append(from);
        if (to > from) sub.append("–").append(to);
        sub.append(" · ").append(who);
        if (!when.isEmpty()) sub.append(" · ").append(when);
        if (c != null) sub.append(" · ").append(c.optString("abbreviatedOid"));
        if (from >= 1 && from <= lines.length) {
            String code = lines[from - 1];
            if (code.length() > 90) code = code.substring(0, 90);
            sub.append("\n").append(code);
        }
        int age = Math.max(1, Math.min(10, o.optInt("age", 10)));
        int color = ageColor(age);
        Row r = new Row(R.drawable.ic_commit, false, head, sub.toString(), false, true).tint(color);
        r.dot = color;
        return r;
    }

    private int ageColor(int age) {
        // newer commits are warmer
        float t = (age - 1) / 9f;
        int base = Ui.color(this, R.color.accent);
        int old = Ui.color(this, R.color.text_secondary);
        int rr = (int) (android.graphics.Color.red(base) * (1 - t) + android.graphics.Color.red(old) * t);
        int gg = (int) (android.graphics.Color.green(base) * (1 - t) + android.graphics.Color.green(old) * t);
        int bb = (int) (android.graphics.Color.blue(base) * (1 - t) + android.graphics.Color.blue(old) * t);
        return android.graphics.Color.rgb(rr, gg, bb);
    }

    @Override
    protected void onItem(JSONObject o) {
        JSONObject c = o.optJSONObject("commit");
        if (c == null) return;
        Intent i = CommitDiffActivity.commit(this, c.optString("oid"), path);
        startActivity(i);
    }
}
