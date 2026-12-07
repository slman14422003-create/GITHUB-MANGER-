package com.ghmanager.app;

import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Dependabot, code scanning and secret scanning alerts. Extra "mode": dependabot, code or secret. */
public class AlertsActivity extends ListScreen {
    private String mode = "dependabot";

    @Override
    protected void onCreate(android.os.Bundle b) {
        String m = getIntent().getStringExtra("mode");
        if (m != null) mode = m;
        super.onCreate(b);
    }

    @Override
    protected int titleRes() {
        return "code".equals(mode) ? R.string.x_alerts_code : "secret".equals(mode) ? R.string.x_alerts_secret
                : R.string.x_alerts_dependabot;
    }

    @Override
    protected String[] chipLabels() {
        return new String[]{getString(R.string.x_open), getString("secret".equals(mode) ? R.string.x_resolved
                : R.string.x_dismissed)};
    }

    private String state() {
        return chip == 0 ? "open" : "secret".equals(mode) ? "resolved" : "dismissed";
    }

    @Override
    protected String cacheKey() {
        return "alerts:" + mode + ":" + state() + ":" + owner + "/" + repo;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        if ("code".equals(mode)) return api.feat().codeScanningAlerts(owner, repo, state());
        if ("secret".equals(mode)) return api.feat().secretAlerts(owner, repo, state());
        return api.feat().dependabotAlerts(owner, repo, state());
    }

    @Override
    protected int emptyRes() {
        return R.string.x_no_alerts;
    }

    private int sevColor(String s) {
        switch (s == null ? "" : s.toLowerCase(java.util.Locale.ROOT)) {
            case "critical":
            case "high":
            case "error":
                return Ui.color(this, R.color.bad);
            case "medium":
            case "moderate":
            case "warning":
                return Ui.color(this, R.color.warn);
            case "low":
            case "note":
                return Ui.color(this, R.color.info);
            default:
                return Ui.color(this, R.color.text_secondary);
        }
    }

    private String severity(JSONObject o) {
        if ("code".equals(mode)) {
            JSONObject rule = o.optJSONObject("rule");
            if (rule == null) return "";
            String s = rule.optString("security_severity_level");
            return s.isEmpty() || "null".equals(s) ? rule.optString("severity") : s;
        }
        if ("secret".equals(mode)) return "";
        JSONObject adv = o.optJSONObject("security_advisory");
        return adv == null ? "" : adv.optString("severity");
    }

    private String path(JSONObject o) {
        if ("code".equals(mode)) {
            JSONObject mi = o.optJSONObject("most_recent_instance");
            JSONObject loc = mi == null ? null : mi.optJSONObject("location");
            return loc == null ? "" : loc.optString("path");
        }
        if ("dependabot".equals(mode)) {
            JSONObject dep = o.optJSONObject("dependency");
            return dep == null ? "" : dep.optString("manifest_path");
        }
        return "";
    }

    private int line(JSONObject o) {
        if (!"code".equals(mode)) return 0;
        JSONObject mi = o.optJSONObject("most_recent_instance");
        JSONObject loc = mi == null ? null : mi.optJSONObject("location");
        return loc == null ? 0 : loc.optInt("start_line");
    }

    @Override
    protected Row row(JSONObject o) {
        String sev = severity(o);
        String title;
        String sub;
        if ("code".equals(mode)) {
            JSONObject rule = o.optJSONObject("rule");
            title = rule == null ? "" : rule.optString("description");
            int ln = line(o);
            sub = path(o) + (ln > 0 ? ":" + ln : "");
        } else if ("secret".equals(mode)) {
            title = o.optString("secret_type_display_name", o.optString("secret_type"));
            sub = "#" + o.optInt("number");
        } else {
            JSONObject adv = o.optJSONObject("security_advisory");
            title = adv == null ? "" : adv.optString("summary");
            JSONObject dep = o.optJSONObject("dependency");
            JSONObject pkg = dep == null ? null : dep.optJSONObject("package");
            sub = (pkg == null ? "" : pkg.optString("name")) + " · " + path(o);
        }
        int col = sevColor(sev);
        Row r = new Row(R.drawable.ic_shield, false, title, sub, false, true).tint(col);
        r.badge(sev.isEmpty() ? getString(R.string.x_secret_badge) : sev, col);
        return r;
    }

    @Override
    protected void onItem(final JSONObject o) {
        final boolean open = "open".equals(o.optString("state"));
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        labels.add(getString(R.string.x_open_file));
        acts.add(() -> openFile(o));
        if (canWrite) {
            if (open) {
                labels.add(getString("secret".equals(mode) ? R.string.x_resolve : R.string.x_dismiss));
                acts.add(() -> pickReason(o));
            } else {
                labels.add(getString(R.string.x_reopen));
                acts.add(() -> reopen(o));
            }
        }
        labels.add(getString(R.string.open_in_github));
        acts.add(() -> openUrl(o.optString("html_url")));
        choose("#" + o.optInt("number"), labels.toArray(new String[0]), (d, which) -> acts.get(which).run());
    }

    private void openFile(final JSONObject o) {
        if ("secret".equals(mode)) {
            final long n = o.optLong("number");
            bg(() -> {
                JSONArray locs = api.feat().secretLocations(owner, repo, n);
                String p = "";
                int ln = 0;
                for (int i = 0; i < locs.length(); i++) {
                    JSONObject l = locs.optJSONObject(i);
                    JSONObject det = l == null ? null : l.optJSONObject("details");
                    if (det != null && !det.optString("path").isEmpty()) {
                        p = det.optString("path");
                        ln = det.optInt("start_line");
                        break;
                    }
                }
                final String fp = p;
                final int fl = ln;
                post(() -> launch(fp, fl));
            });
            return;
        }
        launch(path(o), line(o));
    }

    private void launch(String p, int ln) {
        if (p == null || p.isEmpty()) {
            startActivity(repoIntent(BrowserActivity.class));
            return;
        }
        EditorActivity.launch(this, p, false, ln);
    }

    private String[] reasons() {
        if ("code".equals(mode)) return new String[]{"false positive", "won't fix", "used in tests"};
        if ("secret".equals(mode)) return new String[]{"false_positive", "wont_fix", "revoked", "used_in_tests"};
        return new String[]{"fix_started", "inaccurate", "no_bandwidth", "not_used", "tolerable_risk"};
    }

    private void pickReason(final JSONObject o) {
        if (!requireWrite()) return;
        final String[] raw = reasons();
        String[] labels = new String[raw.length];
        for (int i = 0; i < raw.length; i++) labels[i] = raw[i].replace('_', ' ');
        choose(getString("secret".equals(mode) ? R.string.x_resolve : R.string.x_dismiss), labels, (d, which) -> {
            LinearLayout box = Ui.box(this);
            final EditText c = Ui.edit(this, getString(R.string.x_comment), null);
            box.addView(c);
            final String reason = raw[which];
            new Dlg(this).setTitle(raw[which].replace('_', ' ')).setView(box)
                    .setPositiveButton(R.string.confirm_ok, (x, w) -> {
                        String cm = c.getText().toString().trim();
                        if (cm.length() > 280) cm = cm.substring(0, 280);
                        final String comment = cm;
                        final long n = o.optLong("number");
                        write(() -> {
                            if ("code".equals(mode)) api.feat().dismissCodeScanning(owner, repo, n, reason, comment);
                            else if ("secret".equals(mode)) api.feat().resolveSecret(owner, repo, n, reason, comment);
                            else api.feat().dismissDependabot(owner, repo, n, reason, comment);
                        });
                    })
                    .setNegativeButton(R.string.cancel, null).show();
        });
    }

    private void reopen(final JSONObject o) {
        if (!requireWrite()) return;
        final long n = o.optLong("number");
        write(() -> {
            if ("code".equals(mode)) api.feat().reopenCodeScanning(owner, repo, n);
            else if ("secret".equals(mode)) api.feat().reopenSecret(owner, repo, n);
            else api.feat().reopenDependabot(owner, repo, n);
        });
    }
}
