package com.ghmanager.app;

import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

/** Review conversations of a pull request: resolve, unresolve and reply. */
public class ReviewThreadsActivity extends ListScreen {
    private long number;

    @Override
    protected int titleRes() {
        return R.string.x_threads;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        number = getIntent().getLongExtra("number", 0);
        super.onCreate(b);
        setSubtitle("#" + number);
    }

    @Override
    protected String[] chipLabels() {
        return new String[]{getString(R.string.st_open), getString(R.string.x_resolved), getString(R.string.filter_all)};
    }

    @Override
    protected String cacheKey() {
        return "threads:" + owner + "/" + repo + ":" + number;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().reviewThreads(owner, repo, number);
    }

    @Override
    protected boolean accept(JSONObject t) {
        boolean res = t.optBoolean("isResolved");
        return chip == 2 || (chip == 0 && !res) || (chip == 1 && res);
    }

    @Override
    protected Row row(JSONObject t) {
        boolean res = t.optBoolean("isResolved");
        JSONObject first = firstComment(t);
        String who = first == null || first.optJSONObject("author") == null ? "" : first.optJSONObject("author").optString("login");
        String where = t.optString("path") + (t.isNull("line") ? "" : ":" + t.optInt("line"));
        String body = first == null ? "" : Fmt.firstLine(first.optString("body"));
        int n = t.optJSONObject("comments") == null || t.optJSONObject("comments").optJSONArray("nodes") == null ? 0
                : t.optJSONObject("comments").optJSONArray("nodes").length();
        int col = Ui.color(this, res ? R.color.ok : R.color.warn);
        Row r = new Row(R.drawable.ic_issue, false, where, who + " · " + body + (n > 1 ? " (" + n + ")" : ""), false, true)
                .tint(col);
        if (res) r.badge(getString(R.string.x_resolved), col);
        else if (t.optBoolean("isOutdated")) r.badge(getString(R.string.x_outdated), col);
        return r;
    }

    private JSONObject firstComment(JSONObject t) {
        JSONObject c = t.optJSONObject("comments");
        JSONArray a = c == null ? null : c.optJSONArray("nodes");
        return a == null || a.length() == 0 ? null : a.optJSONObject(0);
    }

    @Override
    protected void onItem(final JSONObject t) {
        final boolean res = t.optBoolean("isResolved");
        StringBuilder sb = new StringBuilder();
        JSONObject c = t.optJSONObject("comments");
        JSONArray a = c == null ? null : c.optJSONArray("nodes");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject m = a.optJSONObject(i);
            JSONObject au = m == null ? null : m.optJSONObject("author");
            if (m == null) continue;
            sb.append(au == null ? "" : au.optString("login")).append(": ").append(m.optString("body")).append("\n\n");
        }
        final String id = t.optString("id");
        new Dlg(this).setTitle(t.optString("path")).setMessage(sb.toString().trim())
                .setPositiveButton(res ? R.string.x_unresolve : R.string.x_resolve, (d, w) -> {
                    if (!requireWrite()) return;
                    write(() -> api.feat().resolveThread(id, !res));
                })
                .setNeutralButton(R.string.x_reply, (d, w) -> replyDialog(id))
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void replyDialog(final String id) {
        if (!requireWrite()) return;
        LinearLayout box = Ui.box(this);
        final EditText body = Ui.editMulti(this, getString(R.string.comment_hint), null, 4);
        box.addView(body);
        new Dlg(this).setTitle(R.string.x_reply).setView(box)
                .setPositiveButton(R.string.send, (d, w) -> {
                    final String t = body.getText().toString().trim();
                    if (t.isEmpty()) return;
                    write(() -> api.feat().replyThread(id, t));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
