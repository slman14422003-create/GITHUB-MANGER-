package com.ghmanager.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** The GitHub notification inbox: unread / all, open the item, mark one or everything as read. */
public class NotificationsActivity extends BaseRepoActivity {
    private static final int PER_PAGE = 40;
    private final List<JSONObject> all = new ArrayList<>();
    private boolean showAll = false;
    private int page = 1;
    private boolean hasMore = false;
    private int gen = 0;
    private final List<JSONObject> shownList = new ArrayList<>();
    private String reasonFilter = "";
    private String repoFilter = "";
    private static final String[] REASONS = {"assign", "author", "comment", "ci_activity", "invitation", "manual", "mention",
            "review_requested", "security_alert", "state_change", "subscribed", "team_mention"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        bindHeader(getString(R.string.nt_title), getString(R.string.nt_sub));
        initList();
        btnRefresh.setOnClickListener(v -> load(true));
        action(btnA1, R.drawable.ic_check_circle, R.string.nt_mark_all, v -> confirm(getString(R.string.nt_mark_all),
                getString(R.string.nt_mark_all_msg), R.string.nt_mark_all_go, this::markAll));
        action(btnA2, R.drawable.ic_filter, R.string.nt_filter, v -> filterMenu());
        listView.setOnItemClickListener((p, v, pos, id) -> {
            if (pos == shownList.size()) {
                page++;
                load(false);
                return;
            }
            if (pos < 0 || pos > shownList.size()) return;
            openItem(shownList.get(pos));
        });
        listView.setOnItemLongClickListener((p, v, pos, id) -> {
            if (pos < 0 || pos >= shownList.size()) return false;
            itemMenu(shownList.get(pos));
            return true;
        });
        buildChips();
        load(true);
    }

    private void buildChips() {
        chipRow.removeAllViews();
        String[] names = {getString(R.string.nt_unread), getString(R.string.filter_all)};
        for (int i = 0; i < names.length; i++) {
            final boolean wantAll = i == 1;
            TextView c = Ui.chip(this, names[i], wantAll == showAll);
            c.setOnClickListener(v -> {
                showAll = wantAll;
                buildChips();
                load(true);
            });
            chipRow.addView(c);
        }
        filterScroll.setVisibility(View.VISIBLE);
    }

    private void load(final boolean reset) {
        if (reset) page = 1;
        final int pg = page;
        final boolean wantAll = showAll;
        final int myGen = ++gen;
        loading(true);
        io.execute(() -> {
            try {
                JSONArray arr = api.listNotifications(wantAll, pg, PER_PAGE);
                final List<JSONObject> tmp = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) tmp.add(arr.getJSONObject(i));
                post(() -> {
                    if (myGen != gen) return;
                    loading(false);
                    showStatus(null);
                    if (pg == 1) all.clear();
                    all.addAll(tmp);
                    hasMore = tmp.size() >= PER_PAGE;
                    render();
                });
            } catch (Exception e) {
                if (myGen == gen) fail(e);
            }
        });
    }

    private static int iconFor(String type) {
        if ("PullRequest".equals(type)) return R.drawable.ic_pr;
        if ("Issue".equals(type)) return R.drawable.ic_issue;
        if ("Commit".equals(type)) return R.drawable.ic_commit;
        if ("Release".equals(type)) return R.drawable.ic_tag;
        return R.drawable.ic_info;
    }

    private void render() {
        List<Row> rows = new ArrayList<>();
        shownList.clear();
        for (JSONObject o : all) {
            if (!reasonFilter.isEmpty() && !reasonFilter.equals(o.optString("reason"))) continue;
            JSONObject rp = o.optJSONObject("repository");
            if (!repoFilter.isEmpty() && (rp == null || !repoFilter.equals(rp.optString("full_name")))) continue;
            shownList.add(o);
            JSONObject subject = o.optJSONObject("subject");
            JSONObject repoObj = o.optJSONObject("repository");
            String type = subject == null ? "" : subject.optString("type");
            StringBuilder sub = new StringBuilder();
            if (repoObj != null) sub.append(repoObj.optString("full_name"));
            String reason = o.optString("reason").replace('_', ' ');
            if (!reason.isEmpty()) sub.append(" · ").append(reason);
            String ago = Fmt.ago(Fmt.s(o, "updated_at"));
            if (!ago.isEmpty()) sub.append(" · ").append(ago);
            boolean unread = o.optBoolean("unread");
            Row r = new Row(iconFor(type), false, subject == null ? "" : subject.optString("title"),
                    sub.toString(), false, true);
            if (unread) r.badge(getString(R.string.nt_new), Ui.color(this, R.color.accent_text));
            rows.add(r);
        }
        if (hasMore) rows.add(new Row(R.drawable.ic_refresh, false, getString(R.string.load_more), null, false, false));
        adapter.setRows(rows);
        showEmpty(shownList.isEmpty(), R.string.nt_none);
        String active = reasonFilter.isEmpty() && repoFilter.isEmpty() ? getString(R.string.nt_sub)
                : getString(R.string.nt_active_filter, (reasonFilter.isEmpty() ? "" : reasonLabel(reasonFilter) + " ") + repoFilter);
        setSubtitle(active);
    }

    private String reasonLabel(String r) {
        int res = getResources().getIdentifier("nt_r_" + r, "string", getPackageName());
        return res == 0 ? r.replace('_', ' ') : getString(res);
    }

    private void filterMenu() {
        String[] opts = {getString(R.string.nt_f_reason), getString(R.string.nt_f_repo), getString(R.string.nt_f_clear)};
        choose(getString(R.string.nt_filter), opts, (d, w) -> {
            if (w == 0) {
                final String[] labels = new String[REASONS.length + 1];
                labels[0] = getString(R.string.nt_f_any);
                for (int i = 0; i < REASONS.length; i++) labels[i + 1] = reasonLabel(REASONS[i]);
                choose(getString(R.string.nt_f_reason), labels, (d2, i) -> {
                    reasonFilter = i == 0 ? "" : REASONS[i - 1];
                    render();
                });
            } else if (w == 1) {
                final List<String> repos = new ArrayList<>();
                for (JSONObject o : all) {
                    JSONObject rp = o.optJSONObject("repository");
                    String f = rp == null ? "" : rp.optString("full_name");
                    if (!f.isEmpty() && !repos.contains(f)) repos.add(f);
                }
                repos.add(0, getString(R.string.nt_f_any));
                choose(getString(R.string.nt_f_repo), repos.toArray(new String[0]), (d2, i) -> {
                    repoFilter = i == 0 ? "" : repos.get(i);
                    render();
                });
            } else {
                reasonFilter = "";
                repoFilter = "";
                render();
            }
        });
    }

    private void itemMenu(final JSONObject o) {
        final String id = o.optString("id");
        JSONObject rp = o.optJSONObject("repository");
        final String full = rp == null ? "" : rp.optString("full_name");
        final int cut = full.indexOf('/');
        String[] opts = {getString(R.string.nt_open), getString(R.string.nt_mark_one), getString(R.string.nt_mute),
                getString(R.string.nt_unmute), getString(R.string.nt_mark_repo)};
        choose(o.optJSONObject("subject") == null ? full : o.optJSONObject("subject").optString("title"), opts, (d, w) -> {
            if (w == 0) openItem(o);
            else if (w == 1) bg(() -> {
                api.markNotificationRead(id);
                post(() -> load(true));
            });
            else if (w == 2 || w == 3) {
                final boolean mute = w == 2;
                bg(() -> {
                    api.ext().muteThread(id, mute);
                    post(() -> toast(mute ? R.string.nt_muted : R.string.nt_unmuted));
                });
            } else if (cut > 0) bg(() -> {
                api.ext().markRepoRead(full.substring(0, cut), full.substring(cut + 1));
                post(() -> {
                    toast(R.string.nt_repo_marked);
                    load(true);
                });
            });
        });
    }

    private void openItem(final JSONObject o) {
        final String id = o.optString("id");
        if (o.optBoolean("unread")) {
            io.execute(() -> {
                try {
                    api.markNotificationRead(id);
                } catch (Exception ignored) {
                }
            });
            try {
                o.put("unread", false);
            } catch (Exception ignored) {
            }
            render();
        }
        JSONObject subject = o.optJSONObject("subject");
        JSONObject repoObj = o.optJSONObject("repository");
        Intent target = subject == null ? null : DeepLinks.forApiUrl(this, subject.optString("url"));
        if (target == null && repoObj != null) target = DeepLinks.forUrl(this, repoObj.optString("html_url"));
        if (target != null) {
            startActivity(target);
            return;
        }
        if (repoObj != null) openUrl(repoObj.optString("html_url"));
    }

    private void markAll() {
        bg(() -> {
            api.markAllNotificationsRead();
            post(() -> {
                toast(R.string.nt_marked);
                load(true);
            });
        });
    }
}
