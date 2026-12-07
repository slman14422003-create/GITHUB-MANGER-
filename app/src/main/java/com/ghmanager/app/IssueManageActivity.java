package com.ghmanager.app;

import android.content.Intent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Everything about one issue beyond the conversation: labels, assignees, milestone, lock, transfer and more. */
public class IssueManageActivity extends HubScreen {
    private static final String[] REACTIONS = {"+1", "-1", "laugh", "confused", "heart", "hooray", "rocket", "eyes"};
    private static final String[] EMOJI = {"\uD83D\uDC4D", "\uD83D\uDC4E", "\uD83D\uDE04", "\uD83D\uDE15", "\u2764\uFE0F",
            "\uD83C\uDF89", "\uD83D\uDE80", "\uD83D\uDC40"};
    private static final String[] LOCK_REASONS = {"", "off-topic", "too heated", "resolved", "spam"};
    private long number;
    private JSONObject issue;
    private boolean subscribed;

    @Override
    protected int titleRes() {
        return R.string.x_manage_issue;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        super.onCreate(b);
        number = getIntent().getLongExtra("number", 0);
        setSubtitle("#" + number);
    }

    @Override
    protected void fetchData() throws Exception {
        JSONObject i = api.getIssue(owner, repo, number);
        boolean sub = false;
        try {
            sub = api.feat().isSubscribed(i.optString("node_id"));
        } catch (Exception ignored) {
        }
        issue = i;
        subscribed = sub;
    }

    @Override
    protected void build() {
        if (issue == null) return;
        JSONArray labels = issue.optJSONArray("labels");
        StringBuilder ln = new StringBuilder();
        for (int i = 0; labels != null && i < labels.length(); i++) {
            JSONObject l = labels.optJSONObject(i);
            if (l != null) ln.append(ln.length() > 0 ? ", " : "").append(l.optString("name"));
        }
        JSONArray as = issue.optJSONArray("assignees");
        StringBuilder an = new StringBuilder();
        for (int i = 0; as != null && i < as.length(); i++) {
            JSONObject a = as.optJSONObject(i);
            if (a != null) an.append(an.length() > 0 ? ", " : "").append(a.optString("login"));
        }
        JSONObject ms = issue.optJSONObject("milestone");
        final boolean locked = issue.optBoolean("locked");

        section(getString(R.string.x_details));
        addRow(new Row(R.drawable.ic_tag, true, getString(R.string.x_labels), ln.length() == 0 ? null : ln.toString(),
                false, canWrite), canWrite ? v -> labelsDialog() : null);
        addRow(new Row(R.drawable.ic_user, true, getString(R.string.x_assignees), an.length() == 0 ? null : an.toString(),
                false, canWrite), canWrite ? v -> assigneesDialog() : null);
        addRow(new Row(R.drawable.ic_target, true, getString(R.string.x_milestone),
                ms == null ? null : ms.optString("title"), false, canWrite), canWrite ? v -> milestoneDialog() : null);

        JSONObject rx = issue.optJSONObject("reactions");
        StringBuilder rs = new StringBuilder();
        for (int i = 0; rx != null && i < REACTIONS.length; i++) {
            int n = rx.optInt(REACTIONS[i]);
            if (n > 0) rs.append(rs.length() > 0 ? "  " : "").append(EMOJI[i]).append(' ').append(n);
        }
        addRow(new Row(R.drawable.ic_star, false, getString(R.string.x_reactions), rs.length() == 0 ? null : rs.toString(),
                false, true), v -> reactionDialog());

        List<TaskList.Item> tasks = TaskList.parse(Fmt.s(issue, "body"));
        if (!tasks.isEmpty()) {
            section(getString(R.string.x_tasks));
            for (final TaskList.Item t : tasks) {
                final CheckBox cb = Ui.check(this, t.text, t.checked);
                cb.setEnabled(canWrite);
                cb.setOnClickListener(v -> {
                    final boolean now = cb.isChecked();
                    final String body = TaskList.toggle(Fmt.s(issue, "body"), t.index, now);
                    run(() -> api.feat().patchIssue(owner, repo, number, new JSONObject().put("body", body)));
                });
                content.addView(cb);
            }
        }

        section(getString(R.string.more));
        addRow(new Row(R.drawable.ic_history, false, getString(R.string.x_timeline), null, false, true), v -> {
            Intent i = repoIntent(TimelineActivity.class);
            i.putExtra("number", number);
            startActivity(i);
        });
        addRow(new Row(R.drawable.ic_bell, false,
                getString(subscribed ? R.string.x_unsubscribe : R.string.x_subscribe), null, false, false),
                v -> run(() -> api.feat().setSubscription(issue.optString("node_id"), !subscribed)));
        if (canWrite) {
            addRow(new Row(R.drawable.ic_lock, false, getString(locked ? R.string.x_unlock : R.string.x_lock),
                    locked ? issue.optString("active_lock_reason") : null, false, false), v -> {
                if (locked) {
                    run(() -> api.feat().lockIssue(owner, repo, number, false, null));
                } else {
                    String[] names = {getString(R.string.x_lock_none), "off-topic", "too heated", "resolved", "spam"};
                    choose(getString(R.string.x_lock), names, (d, which) ->
                            run(() -> api.feat().lockIssue(owner, repo, number, true, LOCK_REASONS[which])));
                }
            });
            if (!issue.has("pull_request")) {
                addRow(new Row(R.drawable.ic_share, false, getString(R.string.x_transfer_issue), null, false, true),
                        v -> transferDialog());
            }
        }
    }

    private void labelsDialog() {
        showProgress(getString(R.string.working));
        bg(() -> {
            final JSONArray all = api.feat().listLabels(owner, repo);
            post(() -> {
                hideProgress();
                final String[] names = new String[all.length()];
                final boolean[] on = new boolean[all.length()];
                JSONArray cur = issue.optJSONArray("labels");
                for (int i = 0; i < all.length(); i++) {
                    names[i] = all.optJSONObject(i).optString("name");
                    for (int k = 0; cur != null && k < cur.length(); k++) {
                        JSONObject c = cur.optJSONObject(k);
                        if (c != null && names[i].equals(c.optString("name"))) on[i] = true;
                    }
                }
                new Dlg(this).setTitle(R.string.x_labels)
                        .setMultiChoiceItems(names, on, (d, which, checked) -> on[which] = checked)
                        .setPositiveButton(R.string.save, (d, w) -> {
                            final List<String> sel = new ArrayList<>();
                            for (int i = 0; i < names.length; i++) if (on[i]) sel.add(names[i]);
                            run(() -> api.feat().setIssueLabels(owner, repo, number, sel));
                        })
                        .setNegativeButton(R.string.cancel, null).show();
            });
        });
    }

    private void assigneesDialog() {
        showProgress(getString(R.string.working));
        bg(() -> {
            final JSONArray all = api.feat().assignees(owner, repo);
            post(() -> {
                hideProgress();
                final String[] names = new String[all.length()];
                final boolean[] on = new boolean[all.length()];
                JSONArray cur = issue.optJSONArray("assignees");
                for (int i = 0; i < all.length(); i++) {
                    names[i] = all.optJSONObject(i).optString("login");
                    for (int k = 0; cur != null && k < cur.length(); k++) {
                        JSONObject c = cur.optJSONObject(k);
                        if (c != null && names[i].equals(c.optString("login"))) on[i] = true;
                    }
                }
                new Dlg(this).setTitle(R.string.x_assignees)
                        .setMultiChoiceItems(names, on, (d, which, checked) -> on[which] = checked)
                        .setPositiveButton(R.string.save, (d, w) -> {
                            final JSONArray sel = new JSONArray();
                            for (int i = 0; i < names.length; i++) if (on[i]) sel.put(names[i]);
                            run(() -> api.feat().patchIssue(owner, repo, number, new JSONObject().put("assignees", sel)));
                        })
                        .setNegativeButton(R.string.cancel, null).show();
            });
        });
    }

    private void milestoneDialog() {
        showProgress(getString(R.string.working));
        bg(() -> {
            final JSONArray all = api.feat().listMilestones(owner, repo, "open");
            post(() -> {
                hideProgress();
                final String[] names = new String[all.length() + 1];
                names[0] = getString(R.string.x_none);
                for (int i = 0; i < all.length(); i++) names[i + 1] = all.optJSONObject(i).optString("title");
                choose(getString(R.string.x_milestone), names, (d, which) -> {
                    final Object val = which == 0 ? JSONObject.NULL : (Object) all.optJSONObject(which - 1).optLong("number");
                    run(() -> api.feat().patchIssue(owner, repo, number, new JSONObject().put("milestone", val)));
                });
            });
        });
    }

    private void reactionDialog() {
        choose(getString(R.string.x_reactions), EMOJI, (d, which) ->
                run(() -> api.feat().addIssueReaction(owner, repo, number, REACTIONS[which])));
    }

    private void transferDialog() {
        LinearLayout box = Ui.box(this);
        final EditText o = Ui.edit(this, getString(R.string.x_target_owner), owner);
        final EditText r = Ui.edit(this, getString(R.string.x_target_repo), null);
        box.addView(o);
        box.addView(r);
        new Dlg(this).setTitle(R.string.x_transfer_issue).setView(box)
                .setPositiveButton(R.string.x_transfer, (d, w) -> {
                    final String to = o.getText().toString().trim();
                    final String tr = r.getText().toString().trim();
                    if (to.isEmpty() || tr.isEmpty()) return;
                    confirm(getString(R.string.x_transfer_issue), to + "/" + tr, R.string.x_transfer, () -> {
                        showProgress(getString(R.string.working));
                        bg(() -> {
                            api.feat().transferIssue(owner, repo, number, issue.optString("node_id"), to, tr);
                            post(() -> {
                                hideProgress();
                                toast(R.string.done_ok);
                                finish();
                            });
                        });
                    });
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
