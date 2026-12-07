package com.ghmanager.app;

import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import org.json.JSONObject;

import java.util.Arrays;

/** GitHub Pages: status, enable, settings, rebuild and disable. */
public class PagesActivity extends HubScreen {
    private JSONObject pages;
    private JSONObject build;

    @Override
    protected int titleRes() {
        return R.string.x_pages;
    }

    @Override
    protected void fetchData() throws Exception {
        pages = api.feat().pages(owner, repo);
        build = null;
        if (pages != null) {
            try {
                build = api.feat().latestPagesBuild(owner, repo);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void build() {
        if (pages == null) {
            note(getString(R.string.x_pages_off), R.color.text_secondary);
            if (canWrite) {
                addRow(new Row(R.drawable.ic_play, true, getString(R.string.x_pages_enable), null, false, true),
                        v -> settings(false));
            }
            return;
        }
        final String url = pages.optString("html_url");
        section(getString(R.string.x_status));
        int col = Ui.color(this, "built".equals(pages.optString("status")) ? R.color.ok
                : "errored".equals(pages.optString("status")) ? R.color.bad : R.color.warn);
        addRow(new Row(R.drawable.ic_language, true, url, null, false, !url.isEmpty()).badge(
                pages.optString("status", "-"), col), v -> {
            if (!url.isEmpty()) openUrl(url);
        });
        JSONObject src = pages.optJSONObject("source");
        if (src != null) {
            addRow(new Row(R.drawable.ic_branch, true, src.optString("branch") + " " + src.optString("path"), null,
                    false, false), null);
        }
        if (build != null) {
            String sub = build.optString("status") + " · " + Fmt.ago(build.optString("updated_at"));
            JSONObject err = build.optJSONObject("error");
            if (err != null && !err.optString("message").isEmpty() && !"null".equals(err.optString("message"))) {
                sub += "\n" + err.optString("message");
            }
            addRow(new Row(R.drawable.ic_run, true, getString(R.string.x_pages_build), sub, false, false), null);
        }
        if (!canWrite) return;
        section(getString(R.string.x_actions));
        addRow(new Row(R.drawable.ic_settings, true, getString(R.string.x_pages_settings), null, false, true),
                v -> settings(true));
        addRow(new Row(R.drawable.ic_refresh, true, getString(R.string.x_pages_rebuild), null, false, true),
                v -> run(() -> api.feat().buildPages(owner, repo)));
        addRow(new Row(R.drawable.ic_cancel, true, getString(R.string.x_pages_disable), null, false, true),
                v -> confirm(getString(R.string.x_pages_disable), getString(R.string.x_pages_disable_msg),
                        R.string.confirm_ok, () -> run(() -> api.feat().disablePages(owner, repo))));
    }

    private void settings(final boolean existing) {
        if (!requireWrite()) return;
        JSONObject src = existing ? pages.optJSONObject("source") : null;
        LinearLayout box = Ui.box(this);
        final EditText br = Ui.edit(this, getString(R.string.x_pages_branch),
                src == null ? branch : src.optString("branch"));
        final Spinner path = Ui.spinner(this, Arrays.asList("/", "/docs"),
                src != null && "/docs".equals(src.optString("path")) ? 1 : 0);
        final EditText cname = Ui.edit(this, getString(R.string.x_pages_cname),
                existing && !pages.isNull("cname") ? pages.optString("cname") : null);
        final CheckBox https = Ui.check(this, R.string.x_pages_https, !existing || pages.optBoolean("https_enforced"));
        box.addView(br);
        box.addView(path);
        if (existing) {
            box.addView(cname);
            box.addView(https);
        }
        new Dlg(this).setTitle(existing ? R.string.x_pages_settings : R.string.x_pages_enable).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String b = br.getText().toString().trim();
                    if (b.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    final String p = path.getSelectedItemPosition() == 1 ? "/docs" : "/";
                    final String cn = cname.getText().toString().trim();
                    run(() -> {
                        if (existing) api.feat().updatePages(owner, repo, b, p, cn, https.isChecked());
                        else api.feat().enablePages(owner, repo, b, p);
                    });
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
