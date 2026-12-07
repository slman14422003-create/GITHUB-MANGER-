package com.ghmanager.app;

import android.content.Intent;
import android.graphics.Typeface;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Pull request control panel: checks, merge methods, auto-merge, reviewers, draft state and threads. */
public class PullDetailActivity extends HubScreen {
    private long number;
    private JSONObject pull;
    private JSONObject repoJson;
    private JSONArray runs = new JSONArray();
    private JSONObject combined;
    private boolean subscribed;

    @Override
    protected int titleRes() {
        return R.string.pull_request;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        super.onCreate(b);
        number = getIntent().getLongExtra("number", 0);
        setSubtitle("#" + number);
        action(btnA1, R.drawable.ic_open, R.string.open_in_github, v -> {
            if (pull != null) openUrl(Fmt.s(pull, "html_url"));
        });
    }

    @Override
    protected void fetchData() throws Exception {
        JSONObject p = api.getPull(owner, repo, number);
        JSONObject rj = api.getRepo(owner, repo);
        JSONObject head = p.optJSONObject("head");
        String sha = head == null ? "" : head.optString("sha");
        JSONArray r = new JSONArray();
        JSONObject c = null;
        if (!sha.isEmpty()) {
            try {
                r = api.feat().checkRuns(owner, repo, sha);
                c = api.feat().combinedStatus(owner, repo, sha);
            } catch (Exception ignored) {
            }
        }
        boolean sub = false;
        try {
            sub = api.feat().isSubscribed(p.optString("node_id"));
        } catch (Exception ignored) {
        }
        pull = p;
        repoJson = rj;
        runs = r;
        combined = c;
        subscribed = sub;
    }

    private String sha() {
        JSONObject head = pull == null ? null : pull.optJSONObject("head");
        return head == null ? "" : head.optString("sha");
    }

    @Override
    protected void build() {
        if (pull == null) return;
        final boolean open = "open".equals(pull.optString("state"));
        final boolean merged = pull.optBoolean("merged");
        final boolean draft = pull.optBoolean("draft");
        TextView t = Ui.body(this, pull.optString("title"), 18, R.color.text_primary);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(t);
        JSONObject h = pull.optJSONObject("head");
        JSONObject b = pull.optJSONObject("base");
        StringBuilder meta = new StringBuilder(merged ? getString(R.string.merged)
                : open ? (draft ? getString(R.string.x_draft) : getString(R.string.st_open)) : getString(R.string.st_closed));
        if (h != null && b != null) meta.append("\n").append(h.optString("ref")).append(" → ").append(b.optString("ref"));
        meta.append("\n+").append(pull.optInt("additions")).append("  −").append(pull.optInt("deletions"));
        text(meta.toString(), 13, R.color.text_secondary);

        section(getString(R.string.x_checks));
        int st = ChecksSummary.of(runs, combined);
        int[] cnt = ChecksSummary.counts(runs);
        String sub = getString(R.string.x_checks_counts, cnt[0], cnt[1], cnt[2]);
        Row cr = new Row(R.drawable.ic_status, false, stateLabel(st), sub, false, true).tint(stateColor(st));
        addRow(cr, v -> {
            Intent i = repoIntent(ChecksActivity.class);
            i.putExtra("sha", sha());
            startActivity(i);
        });

        section(getString(R.string.x_review));
        addRow(new Row(R.drawable.ic_issue, true, getString(R.string.x_conversation), null, false, true), v -> {
            Intent i = repoIntent(IssueDetailActivity.class);
            i.putExtra("number", number);
            startActivity(i);
        });
        addRow(new Row(R.drawable.ic_diff, true, getString(R.string.df_pr_files_btn),
                getString(R.string.x_inline_review_sub), false, true),
                v -> startActivity(CommitDiffActivity.pull(this, number)));
        addRow(new Row(R.drawable.ic_check_circle, true, getString(R.string.x_threads), null, false, true), v -> {
            Intent i = repoIntent(ReviewThreadsActivity.class);
            i.putExtra("number", number);
            startActivity(i);
        });
        JSONArray rr = pull.optJSONArray("requested_reviewers");
        StringBuilder names = new StringBuilder();
        for (int i = 0; rr != null && i < rr.length(); i++) {
            JSONObject u = rr.optJSONObject(i);
            if (u != null) names.append(names.length() > 0 ? ", " : "").append(u.optString("login"));
        }
        if (open && canWrite) {
            addRow(new Row(R.drawable.ic_user, false, getString(R.string.x_request_reviewers),
                    names.length() == 0 ? null : names.toString(), false, true), v -> reviewersDialog());
        } else if (names.length() > 0) {
            addRow(new Row(R.drawable.ic_user, false, getString(R.string.x_reviewers), names.toString(), false, false), null);
        }

        if (open && canWrite && !merged) {
            section(getString(R.string.merge_pr));
            String ms = pull.optString("mergeable_state");
            if (!ms.isEmpty() && !"unknown".equals(ms)) {
                note(ms.replace('_', ' '), "clean".equals(ms) ? R.color.ok : "dirty".equals(ms) ? R.color.bad : R.color.warn);
            }
            if (!draft) {
                addRow(new Row(R.drawable.ic_merge, true, getString(R.string.merge_pr), null, false, true),
                        v -> methodPicker(false));
                boolean auto = !pull.isNull("auto_merge");
                addRow(new Row(R.drawable.ic_timer, true,
                        getString(auto ? R.string.x_auto_merge_off : R.string.x_auto_merge_on),
                        getString(R.string.x_auto_merge_sub), false, true), v -> {
                    if (auto) {
                        run(() -> api.feat().disableAutoMerge(pull.optString("node_id")));
                    } else {
                        methodPicker(true);
                    }
                });
            }
            addRow(new Row(R.drawable.ic_edit, false,
                    getString(draft ? R.string.x_ready_for_review : R.string.x_convert_draft), null, false, false),
                    v -> run(() -> api.feat().setDraft(pull.optString("node_id"), !draft)));
            if ("behind".equals(ms)) {
                addRow(new Row(R.drawable.ic_refresh, false, getString(R.string.x_update_branch), null, false, false),
                        v -> run(() -> api.feat().updatePullBranch(owner, repo, number)));
            }
        }

        section(getString(R.string.more));
        addRow(new Row(subscribed ? R.drawable.ic_bell : R.drawable.ic_bell, false,
                getString(subscribed ? R.string.x_unsubscribe : R.string.x_subscribe), null, false, false), v -> {
            run(() -> api.feat().setSubscription(pull.optString("node_id"), !subscribed));
        });
        if (canWrite && !merged) {
            addRow(new Row(open ? R.drawable.ic_cancel : R.drawable.ic_undo, false,
                    getString(open ? R.string.close_item : R.string.reopen_item), null, false, false),
                    v -> run(() -> api.feat().setPullState(owner, repo, number, !open)));
        }
    }

    private void methodPicker(final boolean auto) {
        final List<String> ids = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        if (repoJson == null || repoJson.optBoolean("allow_merge_commit", true)) {
            ids.add("merge");
            labels.add(getString(R.string.merge_commit));
        }
        if (repoJson == null || repoJson.optBoolean("allow_squash_merge", true)) {
            ids.add("squash");
            labels.add(getString(R.string.merge_squash));
        }
        if (repoJson == null || repoJson.optBoolean("allow_rebase_merge", true)) {
            ids.add("rebase");
            labels.add(getString(R.string.merge_rebase));
        }
        choose(getString(R.string.pr_merge_method), labels.toArray(new String[0]), (d, which) -> {
            final String m = ids.get(which);
            confirm(getString(auto ? R.string.x_auto_merge_on : R.string.merge_pr), labels.get(which),
                    auto ? R.string.x_enable : R.string.merge, () -> {
                        if (auto) run(() -> api.feat().enableAutoMerge(pull.optString("node_id"), m));
                        else run(() -> api.mergePull(owner, repo, number, m));
                    });
        });
    }

    private void reviewersDialog() {
        LinearLayout box = Ui.box(this);
        final EditText users = Ui.edit(this, getString(R.string.x_reviewers_hint), null);
        box.addView(users);
        new Dlg(this).setTitle(R.string.x_request_reviewers).setView(box)
                .setPositiveButton(R.string.send, (d, w) -> {
                    final List<String> l = new ArrayList<>();
                    for (String s : users.getText().toString().split("[,\\s]+")) {
                        if (!s.trim().isEmpty()) l.add(s.trim().replace("@", ""));
                    }
                    if (l.isEmpty()) return;
                    run(() -> api.feat().requestReviewers(owner, repo, number, l, null));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
