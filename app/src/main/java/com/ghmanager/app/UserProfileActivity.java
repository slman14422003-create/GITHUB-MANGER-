package com.ghmanager.app;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

public class UserProfileActivity extends BaseRepoActivity {
    private LinearLayout content;
    private String login;
    private JSONObject user;
    private JSONObject graph;
    private JSONArray events;
    private boolean following;
    private boolean isMe;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        login = getIntent().getStringExtra("login");
        if (login == null) login = "";
        Accounts.Acc me = Accounts.active(this);
        isMe = me != null && me.login.equalsIgnoreCase(login);
        setContentView(R.layout.activity_detail);
        bindHeader(getString(R.string.pf_title), login);
        content = findViewById(R.id.content);
        btnRefresh.setOnClickListener(v -> load());
        load();
    }

    private void load() {
        loading(true);
        io.execute(() -> {
            try {
                final JSONObject u = api.ext().getUser(login);
                JSONObject g = null;
                JSONArray ev = null;
                boolean f = false;
                try {
                    g = api.ext().profileGraph(login);
                } catch (Exception ignored) {
                }
                try {
                    ev = api.ext().publicEvents(login);
                } catch (Exception ignored) {
                }
                if (!isMe) {
                    try {
                        f = api.ext().isFollowing(login);
                    } catch (Exception ignored) {
                    }
                }
                final JSONObject fg = g;
                final JSONArray fe = ev;
                final boolean ff = f;
                post(() -> {
                    loading(false);
                    showStatus(null);
                    user = u;
                    graph = fg;
                    events = fe;
                    following = ff;
                    render();
                });
            } catch (Exception e) {
                fail(e);
            }
        });
    }

    private void addRow(Row r, View.OnClickListener l) {
        content.addView(Ui.rowView(this, content, r, l));
    }

    private void render() {
        content.removeAllViews();
        if (user == null) return;
        content.addView(card());
        if (!isMe) {
            addRow(new Row(R.drawable.ic_user, true, getString(following ? R.string.pf_unfollow : R.string.pf_follow),
                    getString(following ? R.string.pf_following_now : R.string.pf_not_following), false, false), v -> toggleFollow());
        }
        addRow(new Row(R.drawable.ic_user, true, getString(R.string.pf_followers), String.valueOf(user.optInt("followers")), false, true),
                v -> openList("followers"));
        addRow(new Row(R.drawable.ic_user, true, getString(R.string.pf_following), String.valueOf(user.optInt("following")), false, true),
                v -> openList("following"));
        final String url = Fmt.s(user, "html_url");
        if (!url.isEmpty()) addRow(new Row(R.drawable.ic_open, true, getString(R.string.pf_open_github), null, false, false), v -> openUrl(url));
        JSONObject cc = graph == null ? null : graph.optJSONObject("contributionsCollection");
        if (cc != null) {
            content.addView(Ui.sectionTitle(this, getString(R.string.pf_contrib)));
            JSONObject cal = cc.optJSONObject("contributionCalendar");
            addRow(new Row(R.drawable.ic_chart, true, getString(R.string.pf_c_total), String.valueOf(cal == null ? 0 : cal.optInt("totalContributions")), false, false), null);
            addRow(new Row(R.drawable.ic_commit, true, getString(R.string.pf_c_commits), String.valueOf(cc.optInt("totalCommitContributions")), false, false), null);
            addRow(new Row(R.drawable.ic_issue, true, getString(R.string.pf_c_issues), String.valueOf(cc.optInt("totalIssueContributions")), false, false), null);
            addRow(new Row(R.drawable.ic_pr, true, getString(R.string.pf_c_prs), String.valueOf(cc.optInt("totalPullRequestContributions")), false, false), null);
            addRow(new Row(R.drawable.ic_eye, true, getString(R.string.pf_c_reviews), String.valueOf(cc.optInt("totalPullRequestReviewContributions")), false, false), null);
        }
        JSONObject pin = graph == null ? null : graph.optJSONObject("pinnedItems");
        JSONArray nodes = pin == null ? null : pin.optJSONArray("nodes");
        content.addView(Ui.sectionTitle(this, getString(R.string.pf_pinned)));
        if (nodes == null || nodes.length() == 0) {
            addRow(new Row(R.drawable.ic_repo, false, getString(R.string.pf_no_pinned), null, false, false), null);
        } else {
            for (int i = 0; i < nodes.length(); i++) {
                final JSONObject n = nodes.optJSONObject(i);
                if (n == null) continue;
                JSONObject lang = n.optJSONObject("primaryLanguage");
                String sub = n.optInt("stargazerCount") + " ★" + (lang == null ? "" : " · " + lang.optString("name"));
                JSONObject ow = n.optJSONObject("owner");
                final String o = ow == null ? login : ow.optString("login");
                final String name = n.optString("name");
                addRow(new Row(R.drawable.ic_repo, true, n.optString("nameWithOwner"), sub, n.optBoolean("isPrivate"), true), v -> {
                    Intent it = new Intent(this, BrowserActivity.class);
                    it.putExtra("owner", o);
                    it.putExtra("repo", name);
                    startActivity(it);
                });
            }
        }
        content.addView(Ui.sectionTitle(this, getString(R.string.pf_events)));
        int shown = 0;
        for (int i = 0; events != null && i < events.length() && shown < 15; i++) {
            JSONObject e = events.optJSONObject(i);
            if (e == null) continue;
            JSONObject r = e.optJSONObject("repo");
            String repoName = r == null ? "" : r.optString("name");
            addRow(new Row(R.drawable.ic_history, false, getString(eventRes(e.optString("type")), repoName), Fmt.ago(e.optString("created_at")), false, false), null);
            shown++;
        }
        if (shown == 0) addRow(new Row(R.drawable.ic_history, false, getString(R.string.pf_no_events), null, false, false), null);
    }

    private static int eventRes(String t) {
        switch (t) {
            case "PushEvent":
                return R.string.pf_ev_push;
            case "IssuesEvent":
                return R.string.pf_ev_issue;
            case "PullRequestEvent":
            case "PullRequestReviewEvent":
                return R.string.pf_ev_pr;
            case "IssueCommentEvent":
            case "CommitCommentEvent":
            case "PullRequestReviewCommentEvent":
                return R.string.pf_ev_comment;
            case "WatchEvent":
                return R.string.pf_ev_star;
            case "ForkEvent":
                return R.string.pf_ev_fork;
            case "CreateEvent":
                return R.string.pf_ev_create;
            case "DeleteEvent":
                return R.string.pf_ev_delete;
            case "ReleaseEvent":
                return R.string.pf_ev_release;
            default:
                return R.string.pf_ev_other;
        }
    }

    private void openList(String mode) {
        Intent i = new Intent(this, FollowListActivity.class);
        i.putExtra("login", login);
        i.putExtra("mode", mode);
        startActivity(i);
    }

    private void toggleFollow() {
        final boolean want = !following;
        bg(() -> {
            if (want) api.ext().follow(login);
            else api.ext().unfollow(login);
            post(() -> {
                following = want;
                toast(want ? R.string.pf_followed : R.string.pf_unfollowed);
                render();
            });
        });
    }

    private View card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackgroundResource(R.drawable.bg_card);
        int p = Ui.dp(this, 20);
        card.setPadding(p, p, p, p);
        Ui.block(this, card);
        ImageView img = new ImageView(this);
        img.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(img, new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 84)));
        Avatar.load(img, Fmt.s(user, "avatar_url"), 18);
        String name = Fmt.s(user, "name");
        TextView t = new TextView(this);
        t.setText(name.isEmpty() ? login : name);
        t.setTextColor(Ui.color(this, R.color.text_primary));
        t.setTextSize(22);
        t.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = Ui.dp(this, 12);
        card.addView(t, tl);
        TextView lg = new TextView(this);
        lg.setText("@" + login);
        lg.setTextColor(Ui.color(this, R.color.text_secondary));
        lg.setTextSize(14);
        card.addView(lg);
        String bio = Fmt.s(user, "bio");
        if (!bio.isEmpty()) {
            TextView bt = new TextView(this);
            bt.setText(bio);
            bt.setTextColor(Ui.color(this, R.color.text_primary));
            bt.setTextSize(14);
            bt.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bl.topMargin = Ui.dp(this, 10);
            card.addView(bt, bl);
        }
        StringBuilder meta = new StringBuilder();
        for (String k : new String[]{"company", "location", "blog"}) {
            String v = Fmt.s(user, k);
            if (v.isEmpty()) continue;
            if (meta.length() > 0) meta.append(" · ");
            meta.append(v);
        }
        if (meta.length() > 0) {
            TextView mt = new TextView(this);
            mt.setText(meta);
            mt.setTextColor(Ui.color(this, R.color.text_secondary));
            mt.setTextSize(13);
            mt.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ml.topMargin = Ui.dp(this, 8);
            card.addView(mt, ml);
        }
        return card;
    }
}
