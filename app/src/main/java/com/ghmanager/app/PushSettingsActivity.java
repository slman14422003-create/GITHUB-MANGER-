package com.ghmanager.app;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class PushSettingsActivity extends BaseRepoActivity {
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_detail);
        bindHeader(getString(R.string.pu_title), owner == null ? null : owner + "/" + repo);
        content = findViewById(R.id.content);
        btnRefresh.setOnClickListener(v -> render());
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content != null) render();
    }

    private void addRow(Row r, View.OnClickListener l) {
        content.addView(Ui.rowView(this, content, r, l));
    }

    private String eventLabel(String kind) {
        int res = getResources().getIdentifier("pu_ev_" + kind, "string", getPackageName());
        return res == 0 ? kind : getString(res);
    }

    private static String clock(int minutes) {
        return String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private void changed() {
        if (PushClient.on(this)) PushClient.syncAsync(this);
    }

    private String stateText() {
        if (!PushClient.on(this)) return getString(R.string.pu_s_off);
        String s = PushClient.state(this);
        if (s.equals("ok")) return getString(R.string.pu_s_ok);
        if (s.startsWith("fail:")) return getString(R.string.pu_s_fail, s.substring(5));
        return getString(R.string.pu_s_wait);
    }

    private void render() {
        content.removeAllViews();
        content.addView(Ui.sectionTitle(this, getString(R.string.pu_sec_delivery)));
        final Ui.Toggle enable = Ui.toggle(this, content, R.string.pu_enable, R.string.pu_enable_sub, PushClient.on(this));
        enable.onChange((bt, on) -> {
            if (on == PushClient.on(this)) return;
            if (on) turnOn(enable);
            else {
                PushClient.stop(this);
                render();
            }
        });
        content.addView(enable.view);
        String mode = PushClient.mode(this);
        String pkg = PushClient.sp(this).getString(PushClient.K_PKG, "");
        String methodSub = "fcm".equals(mode) ? getString(R.string.pu_m_fcm) : getString(R.string.pu_m_up) + (pkg.isEmpty() ? "" : " · " + PushClient.label(this, pkg));
        addRow(new Row(R.drawable.ic_bolt, true, getString(R.string.pu_method), methodSub, false, true), v -> {
            List<String> opts = new ArrayList<>();
            opts.add(getString(R.string.pu_m_up));
            if (PushClient.fcmAvailable()) opts.add(getString(R.string.pu_m_fcm));
            choose(getString(R.string.pu_method), opts.toArray(new String[0]), (d, w) -> {
                boolean wasOn = PushClient.on(this);
                if (wasOn) PushClient.stop(this);
                PushClient.sp(this).edit().putString(PushClient.K_MODE, w == 0 ? "up" : "fcm").apply();
                if (wasOn) turnOn(null);
                render();
            });
        });
        addRow(new Row(R.drawable.ic_info, false, getString(R.string.pu_status), stateText(), false, false), null);

        content.addView(Ui.sectionTitle(this, getString(R.string.pu_sec_filters)));
        List<String> ev = PushRules.csv(PushClient.sp(this).getString(PushClient.K_EVENTS, ""));
        StringBuilder evs = new StringBuilder();
        for (String k : ev) {
            if (evs.length() > 0) evs.append(", ");
            evs.append(eventLabel(k));
        }
        addRow(new Row(R.drawable.ic_list, true, getString(R.string.pu_events), ev.isEmpty() ? getString(R.string.filter_all) : evs.toString(), false, true), v -> eventsDialog());
        String repos = PushClient.sp(this).getString(PushClient.K_REPOS, "");
        addRow(new Row(R.drawable.ic_repo, true, getString(R.string.pu_repos), repos.isEmpty() ? getString(R.string.pu_repos_all) : repos, false, true), v -> reposDialog());
        if (owner != null && repo != null) {
            final String full = owner + "/" + repo;
            addRow(new Row(R.drawable.ic_add, true, getString(R.string.pu_add_this, full), null, false, false), v -> {
                List<String> l = PushRules.csv(PushClient.sp(this).getString(PushClient.K_REPOS, ""));
                if (!l.contains(full)) l.add(full);
                PushClient.sp(this).edit().putString(PushClient.K_REPOS, PushRules.join(l)).apply();
                changed();
                toast(R.string.pu_added);
                render();
            });
        }

        content.addView(Ui.sectionTitle(this, getString(R.string.pu_sec_display)));
        boolean q = PushClient.sp(this).getBoolean(PushClient.K_QON, false);
        final Ui.Toggle quiet = Ui.toggle(this, content, R.string.pu_quiet, R.string.pu_quiet_sub, q);
        quiet.onChange((bt, on) -> {
            PushClient.sp(this).edit().putBoolean(PushClient.K_QON, on).apply();
            render();
        });
        content.addView(quiet.view);
        if (q) {
            final int from = PushClient.sp(this).getInt(PushClient.K_QFROM, 22 * 60);
            final int to = PushClient.sp(this).getInt(PushClient.K_QTO, 7 * 60);
            addRow(new Row(R.drawable.ic_clock, true, getString(R.string.pu_quiet_from), clock(from), false, true), v -> pickTime(PushClient.K_QFROM, from));
            addRow(new Row(R.drawable.ic_clock, true, getString(R.string.pu_quiet_to), clock(to), false, true), v -> pickTime(PushClient.K_QTO, to));
        }
        final Ui.Toggle group = Ui.toggle(this, content, R.string.pu_group, R.string.pu_group, PushClient.sp(this).getBoolean(PushClient.K_GROUP, true));
        group.onChange((bt, on) -> PushClient.sp(this).edit().putBoolean(PushClient.K_GROUP, on).apply());
        content.addView(group.view);
        final Ui.Toggle wear = Ui.toggle(this, content, R.string.pu_wear, R.string.pu_wear_sub, PushClient.sp(this).getBoolean(PushClient.K_WEAR, true));
        wear.onChange((bt, on) -> PushClient.sp(this).edit().putBoolean(PushClient.K_WEAR, on).apply());
        content.addView(wear.view);

        content.addView(Ui.sectionTitle(this, getString(R.string.pu_webhook)));
        boolean hasSecret = !Store.decrypt(PushClient.sp(this).getString(PushClient.K_SECRET, "")).isEmpty();
        addRow(new Row(R.drawable.ic_lock, true, getString(R.string.pu_secret), getString(hasSecret ? R.string.pu_secret_set : R.string.pu_secret_unset), false, true), v -> secretDialog());
        addRow(new Row(R.drawable.ic_bolt, true, getString(R.string.pu_webhook_create), null, false, true), v -> webhookDialog());
    }

    private void turnOn(final Ui.Toggle t) {
        if (!Mirror.configured()) {
            Mirror.load(this);
        }
        if (!Mirror.configured()) {
            toast(R.string.pu_need_mirror);
            if (t != null) t.setChecked(false);
            return;
        }
        if ("fcm".equals(PushClient.mode(this))) {
            if (!PushClient.fcmAvailable()) {
                toast(R.string.pu_fcm_missing);
                if (t != null) t.setChecked(false);
                return;
            }
            PushClient.startFcm(this);
            render();
            return;
        }
        final List<String> d = PushClient.distributors(this);
        if (d.isEmpty()) {
            toast(R.string.pu_no_distributor);
            if (t != null) t.setChecked(false);
            return;
        }
        if (d.size() == 1) {
            PushClient.startUp(this, d.get(0));
            render();
            return;
        }
        String[] names = new String[d.size()];
        for (int i = 0; i < names.length; i++) names[i] = PushClient.label(this, d.get(i));
        choose(getString(R.string.pu_choose_distributor), names, (dl, w) -> {
            PushClient.startUp(this, d.get(w));
            render();
        });
    }

    private void eventsDialog() {
        final List<String> cur = PushRules.csv(PushClient.sp(this).getString(PushClient.K_EVENTS, ""));
        LinearLayout box = Ui.box(this);
        final List<CheckBox> boxes = new ArrayList<>();
        for (String k : PushRules.KINDS) {
            CheckBox c = Ui.check(this, eventLabel(k), cur.isEmpty() || cur.contains(k));
            boxes.add(c);
            box.addView(c);
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new Dlg(this).setTitle(R.string.pu_events).setView(sv)
                .setPositiveButton(R.string.save, (d, w) -> {
                    List<String> sel = new ArrayList<>();
                    for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).isChecked()) sel.add(PushRules.KINDS[i]);
                    String v = sel.size() == PushRules.KINDS.length ? "" : PushRules.join(sel);
                    PushClient.sp(this).edit().putString(PushClient.K_EVENTS, v).apply();
                    changed();
                    render();
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void reposDialog() {
        LinearLayout box = Ui.box(this);
        final EditText e = Ui.edit(this, getString(R.string.pu_repos_hint), PushClient.sp(this).getString(PushClient.K_REPOS, ""));
        box.addView(e);
        new Dlg(this).setTitle(R.string.pu_repos).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    List<String> ok = new ArrayList<>();
                    for (String r : PushRules.csv(e.getText().toString())) if (PushRules.validRepo(r)) ok.add(r);
                    PushClient.sp(this).edit().putString(PushClient.K_REPOS, PushRules.join(ok)).apply();
                    changed();
                    render();
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void pickTime(final String key, int cur) {
        new TimePickerDialog(this, (v, h, m) -> {
            PushClient.sp(this).edit().putInt(key, h * 60 + m).apply();
            render();
        }, cur / 60, cur % 60, true).show();
    }

    private void secretDialog() {
        LinearLayout box = Ui.box(this);
        final EditText e = Ui.edit(this, getString(R.string.pu_secret_hint), null);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(e);
        new Dlg(this).setTitle(R.string.pu_secret).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String v = e.getText().toString().trim();
                    if (v.length() < 16) {
                        Dlg.stay(d);
                        return;
                    }
                    PushClient.sp(this).edit().putString(PushClient.K_SECRET, Store.encrypt(v)).apply();
                    render();
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void webhookDialog() {
        final String secret = Store.decrypt(PushClient.sp(this).getString(PushClient.K_SECRET, ""));
        if (secret.isEmpty()) {
            toast(R.string.pu_webhook_need);
            return;
        }
        if (!Mirror.configured()) Mirror.load(this);
        final String base = Mirror.clean(Store.mirrorUrl(this));
        if (base.isEmpty()) {
            toast(R.string.pu_need_mirror);
            return;
        }
        LinearLayout box = Ui.box(this);
        final EditText e = Ui.edit(this, getString(R.string.pu_webhook_repo), owner == null ? "" : owner + "/" + repo);
        box.addView(e);
        new Dlg(this).setTitle(R.string.pu_webhook_create).setView(box)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String full = e.getText().toString().trim();
                    if (!PushRules.validRepo(full)) {
                        toast(R.string.tm_bad_repo);
                        Dlg.stay(d);
                        return;
                    }
                    final int cut = full.indexOf('/');
                    final List<String> events = Arrays.asList("workflow_run", "pull_request", "pull_request_review", "issues", "issue_comment", "release");
                    bg(() -> {
                        api.feat().createHook(full.substring(0, cut), full.substring(cut + 1), base + "/webhook/github", secret, events, true);
                        post(() -> toast(R.string.pu_webhook_done));
                    });
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
