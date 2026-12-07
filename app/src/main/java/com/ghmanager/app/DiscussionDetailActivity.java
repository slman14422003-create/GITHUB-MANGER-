package com.ghmanager.app;

import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

/** One discussion with its comments and replies; reply through GraphQL. */
public class DiscussionDetailActivity extends HubScreen {
    private long number;
    private JSONObject disc;

    @Override
    protected int titleRes() {
        return R.string.x_discussions;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        number = getIntent().getLongExtra("number", 0);
        super.onCreate(b);
        setSubtitle("#" + number);
        action(btnA1, R.drawable.ic_open, R.string.open_in_github, v -> {
            if (disc != null) openUrl(disc.optString("url"));
        });
    }

    @Override
    protected void fetchData() throws Exception {
        disc = api.feat().discussion(owner, repo, number);
    }

    private static String login(JSONObject o) {
        JSONObject a = o == null ? null : o.optJSONObject("author");
        return a == null ? "ghost" : a.optString("login");
    }

    @Override
    protected void build() {
        if (disc == null) {
            note(getString(R.string.nothing_here), R.color.text_secondary);
            return;
        }
        section(disc.optString("title"));
        text(login(disc) + " · " + (disc.optJSONObject("category") == null ? ""
                : disc.optJSONObject("category").optString("name")), 13, R.color.text_secondary);
        text(disc.optString("body"), 15, R.color.text_primary);
        addRow(new Row(R.drawable.ic_add, true, getString(R.string.x_add_comment), null, false, true),
                v -> reply(null));
        JSONObject cm = disc.optJSONObject("comments");
        JSONArray nodes = cm == null ? null : cm.optJSONArray("nodes");
        for (int i = 0; nodes != null && i < nodes.length(); i++) {
            final JSONObject c = nodes.optJSONObject(i);
            if (c == null) continue;
            section(login(c) + " · " + Fmt.ago(c.optString("createdAt")));
            text(c.optString("body"), 14, R.color.text_primary);
            JSONObject rp = c.optJSONObject("replies");
            JSONArray rs = rp == null ? null : rp.optJSONArray("nodes");
            for (int k = 0; rs != null && k < rs.length(); k++) {
                JSONObject r = rs.optJSONObject(k);
                if (r == null) continue;
                text("↳ " + login(r) + ": " + r.optString("body"), 13, R.color.text_secondary);
            }
            addRow(new Row(R.drawable.ic_redo, true, getString(R.string.x_reply), null, false, true),
                    v -> reply(c.optString("id")));
        }
    }

    private void reply(final String toId) {
        if (disc == null) return;
        LinearLayout box = Ui.box(this);
        final EditText body = Ui.editMulti(this, getString(R.string.x_reply), null, 4);
        box.addView(body);
        new Dlg(this).setTitle(R.string.x_reply).setView(box)
                .setPositiveButton(R.string.x_send, (d, w) -> {
                    final String t = body.getText().toString().trim();
                    if (t.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    run(() -> api.feat().replyDiscussion(disc.optString("id"), toId, t));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
