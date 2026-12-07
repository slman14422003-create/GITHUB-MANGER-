package com.ghmanager.app;

import android.content.Intent;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.ghmanager.app.GitHubApi.ApiException;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pull requests with filters, check status on every row and a create dialog. */
public class PullsActivity extends ListScreen {
    private static final String[] QUALIFIERS = {"is:open", "is:closed is:unmerged", "is:merged", "is:open author:@me",
            "is:open review-requested:@me"};
    private final Map<Long, Integer> states = new HashMap<>();
    private final RateGate gate = new RateGate();
    private int enrichGen = 0;

    @Override
    protected int titleRes() {
        return R.string.x_pulls;
    }

    @Override
    protected boolean canAdd() {
        return true;
    }

    @Override
    protected boolean paged() {
        return true;
    }

    @Override
    protected String[] chipLabels() {
        return new String[]{getString(R.string.st_open), getString(R.string.st_closed), getString(R.string.merged),
                getString(R.string.x_mine), getString(R.string.x_review_requested)};
    }

    @Override
    protected void onAccessChanged() {
        if (btnA1 != null) btnA1.setVisibility(canWrite ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    @Override
    protected String cacheKey() {
        return "pulls:" + owner + "/" + repo + ":" + chip;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().searchPulls(owner, repo, QUALIFIERS[chip], page, PER_PAGE);
    }

    @Override
    protected Row row(JSONObject o) {
        boolean open = "open".equals(o.optString("state"));
        JSONObject pr = o.optJSONObject("pull_request");
        boolean merged = pr != null && !pr.isNull("merged_at");
        boolean draft = o.optBoolean("draft");
        int color = Ui.color(this, merged ? R.color.info : open ? R.color.ok : R.color.text_secondary);
        JSONObject u = o.optJSONObject("user");
        StringBuilder sub = new StringBuilder("#").append(o.optInt("number"));
        if (u != null) sub.append(" · ").append(u.optString("login"));
        String ago = Fmt.ago(Fmt.s(o, "updated_at"));
        if (!ago.isEmpty()) sub.append(" · ").append(ago);
        Row r = new Row(R.drawable.ic_pr, false, o.optString("title"), sub.toString(), false, true).tint(color);
        Integer st = states.get(o.optLong("number"));
        if (draft) {
            r.badge(getString(R.string.x_draft), Ui.color(this, R.color.text_secondary));
        } else if (merged) {
            r.badge(getString(R.string.merged), color);
        } else if (!open) {
            r.badge(getString(R.string.st_closed), color);
        } else if (st != null && st != ChecksSummary.NONE) {
            int c = Ui.color(this, st == ChecksSummary.OK ? R.color.ok : st == ChecksSummary.FAIL ? R.color.bad
                    : R.color.warn);
            r.badge(st == ChecksSummary.OK ? getString(R.string.x_check_ok)
                    : st == ChecksSummary.FAIL ? getString(R.string.x_check_fail) : getString(R.string.x_check_pending), c);
            r.dot = c;
        }
        return r;
    }

    @Override
    protected void onItem(JSONObject o) {
        Intent i = repoIntent(PullDetailActivity.class);
        i.putExtra("number", o.optLong("number"));
        startActivity(i);
    }

    @Override
    protected void afterLoad(List<JSONObject> data) {
        final int my = ++enrichGen;
        final List<JSONObject> todo = new ArrayList<>();
        for (JSONObject o : data) {
            if ("open".equals(o.optString("state")) && !o.optBoolean("draft")
                    && !states.containsKey(o.optLong("number"))) todo.add(o);
            if (todo.size() >= 15) break;
        }
        if (todo.isEmpty()) return;
        io.execute(() -> {
            for (JSONObject o : todo) {
                if (my != enrichGen || gate.blocked(System.currentTimeMillis())) return;
                try {
                    long n = o.optLong("number");
                    JSONObject pull = api.getPull(owner, repo, n);
                    JSONObject head = pull.optJSONObject("head");
                    String sha = head == null ? "" : head.optString("sha");
                    if (sha.isEmpty()) continue;
                    int s = ChecksSummary.of(api.feat().checkRuns(owner, repo, sha),
                            api.feat().combinedStatus(owner, repo, sha));
                    states.put(n, s);
                    post(this::refreshRows);
                } catch (ApiException e) {
                    if (RateGate.isRateLimited(e.code, e.waitMs, e.getMessage())) {
                        gate.block(RateGate.fallbackWaitMs(e.waitMs), System.currentTimeMillis());
                        return;
                    }
                } catch (Exception ignored) {
                }
            }
        });
    }

    @Override
    protected void onAdd() {
        if (!requireWrite()) return;
        showProgress(getString(R.string.working));
        bg(() -> {
            final List<String> names = new ArrayList<>();
            JSONArray br = api.listBranches(owner, repo);
            for (int i = 0; i < br.length(); i++) names.add(br.getJSONObject(i).optString("name"));
            post(() -> {
                hideProgress();
                createDialog(names);
            });
        });
    }

    private void createDialog(final List<String> names) {
        if (names.size() < 2) {
            toast(R.string.x_need_two_branches);
            return;
        }
        LinearLayout box = Ui.box(this);
        int baseIdx = Math.max(0, names.indexOf(branch));
        int headIdx = baseIdx == 0 ? 1 : 0;
        box.addView(Ui.label(this, getString(R.string.x_base_branch)));
        final Spinner base = Ui.spinner(this, names, baseIdx);
        box.addView(base);
        box.addView(Ui.label(this, getString(R.string.x_compare_branch)));
        final Spinner head = Ui.spinner(this, names, headIdx);
        box.addView(head);
        final TextView cmp = Ui.body(this, "", 12, R.color.text_secondary);
        box.addView(cmp);
        final EditText title = Ui.edit(this, getString(R.string.issue_title), null);
        final EditText body = Ui.editMulti(this, getString(R.string.issue_body), null, 4);
        final EditText reviewers = Ui.edit(this, getString(R.string.x_reviewers_hint), null);
        final CheckBox draft = Ui.check(this, getString(R.string.x_draft), false);
        box.addView(title);
        box.addView(body);
        box.addView(reviewers);
        box.addView(draft);
        final Runnable compare = () -> {
            final String b = names.get(base.getSelectedItemPosition());
            final String h = names.get(head.getSelectedItemPosition());
            if (b.equals(h)) {
                cmp.setText(R.string.x_same_branch);
                return;
            }
            cmp.setText(R.string.working);
            io.execute(() -> {
                try {
                    JSONObject c = api.compare(owner, repo, b, h);
                    final String msg = getString(R.string.x_compare_result, c.optInt("ahead_by"), c.optInt("behind_by"),
                            c.optJSONArray("files") == null ? 0 : c.optJSONArray("files").length());
                    post(() -> cmp.setText(msg));
                } catch (Exception e) {
                    post(() -> cmp.setText(""));
                }
            });
        };
        android.widget.AdapterView.OnItemSelectedListener l = new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> p, android.view.View v, int pos, long id) {
                compare.run();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> p) {
            }
        };
        base.setOnItemSelectedListener(l);
        head.setOnItemSelectedListener(l);
        new Dlg(this).setTitle(R.string.x_new_pull).setView(box)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String t = title.getText().toString().trim();
                    final String b = names.get(base.getSelectedItemPosition());
                    final String h = names.get(head.getSelectedItemPosition());
                    if (t.isEmpty() || b.equals(h)) {
                        Dlg.stay(d);
                        return;
                    }
                    final String bd = body.getText().toString();
                    final boolean dr = draft.isChecked();
                    final List<String> rv = new ArrayList<>();
                    for (String s : reviewers.getText().toString().split("[,\\s]+")) {
                        if (!s.trim().isEmpty()) rv.add(s.trim().replace("@", ""));
                    }
                    write(() -> {
                        JSONObject pr = api.createPull(owner, repo, t, bd, h, b, dr);
                        if (!rv.isEmpty()) {
                            try {
                                api.feat().requestReviewers(owner, repo, pr.optLong("number"), rv, null);
                            } catch (ApiException e) {
                                post(() -> toast(getString(R.string.x_reviewers_failed)));
                            }
                        }
                    });
                })
                .setNegativeButton(R.string.cancel, null).show();
        compare.run();
    }
}
