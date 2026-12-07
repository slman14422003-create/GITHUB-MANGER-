package com.ghmanager.app;

import android.util.Base64;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.Calendar;

/** License, template generation, rename, transfer and archive. */
public class RepoAdminActivity extends HubScreen {
    private JSONObject repoJson = new JSONObject();
    private JSONObject lic;
    private String login = "";

    @Override
    protected int titleRes() {
        return R.string.x_repo_admin;
    }

    @Override
    protected void fetchData() throws Exception {
        JSONObject r = api.getRepo(owner, repo);
        JSONObject l = api.feat().license(owner, repo);
        String u = login;
        if (u.isEmpty()) {
            try {
                u = api.getUser().optString("login");
            } catch (Exception ignored) {
            }
        }
        repoJson = r;
        lic = l;
        login = u;
    }

    private String licenseName() {
        if (lic == null) return getString(R.string.x_none);
        JSONObject li = lic.optJSONObject("license");
        String n = li == null ? "" : li.optString("name");
        return n.isEmpty() ? getString(R.string.x_none) : n;
    }

    @Override
    protected void build() {
        final boolean archived = repoJson.optBoolean("archived");
        section(getString(R.string.x_license));
        addRow(new Row(R.drawable.ic_file, true, licenseName(), lic == null ? null : lic.optString("path"), false,
                lic != null), v -> {
            if (lic != null) showLicense();
        });
        addRow(new Row(R.drawable.ic_edit, true, getString(R.string.x_license_change), null, false, true),
                v -> pickLicense());

        section(getString(R.string.x_repo_admin));
        if (repoJson.optBoolean("is_template")) {
            addRow(new Row(R.drawable.ic_repo, true, getString(R.string.x_from_template), getString(R.string.x_from_template_sub),
                    false, true), v -> templateDialog());
        }
        addRow(new Row(R.drawable.ic_edit, true, getString(R.string.x_rename), repo, false, true), v -> renameDialog());
        addRow(new Row(R.drawable.ic_share, true, getString(R.string.x_transfer), null, false, true),
                v -> transferDialog());
        addRow(new Row(R.drawable.ic_archive, true,
                getString(archived ? R.string.x_unarchive : R.string.x_archive), null, false, true), v -> {
            if (!requireWrite()) return;
            confirm(getString(archived ? R.string.x_unarchive : R.string.x_archive),
                    getString(archived ? R.string.x_unarchive_msg : R.string.x_archive_msg), R.string.confirm_ok,
                    () -> run(() -> api.feat().setArchived(owner, repo, !archived)));
        });
    }

    private void showLicense() {
        bg(() -> {
            JSONObject c = api.getContent(owner, repo, lic.optString("path", "LICENSE"), repoJson.optString("default_branch", "main"));
            String raw = c.optString("content").replace("\n", "");
            final String text = new String(Base64.decode(raw, Base64.DEFAULT), StandardCharsets.UTF_8);
            post(() -> info(licenseName(), text.length() > 6000 ? text.substring(0, 6000) + "\n…" : text));
        });
    }

    private void pickLicense() {
        if (!requireWrite()) return;
        showProgress(getString(R.string.working));
        bg(() -> {
            final JSONArray all;
            try {
                all = api.feat().licenses();
            } catch (Exception e) {
                post(this::hideProgress);
                throw e;
            }
            post(() -> {
                hideProgress();
                final String[] names = new String[all.length()];
                for (int i = 0; i < names.length; i++) names[i] = all.optJSONObject(i).optString("name");
                choose(getString(R.string.x_license_change), names, (d, which) -> {
                    final String key = all.optJSONObject(which).optString("key");
                    confirm(names[which], getString(R.string.x_license_commit_msg), R.string.confirm_ok,
                            () -> applyLicense(key));
                });
            });
        });
    }

    private void applyLicense(final String key) {
        run(() -> {
            JSONObject t = api.feat().licenseTemplate(key);
            String year = String.valueOf(Calendar.getInstance().get(Calendar.YEAR));
            String holder = login.isEmpty() ? owner : login;
            String body = t.optString("body").replace("[year]", year).replace("[yyyy]", year)
                    .replace("[fullname]", holder).replace("[name of copyright owner]", holder);
            String path = lic == null ? "LICENSE" : lic.optString("path", "LICENSE");
            String sha = lic == null ? null : lic.optString("sha");
            String br = repoJson.optString("default_branch", "main");
            api.putFileContent(owner, repo, path, body.getBytes(StandardCharsets.UTF_8),
                    "Set license to " + t.optString("spdx_id", key), br, sha == null || sha.isEmpty() ? null : sha);
        });
    }

    private void templateDialog() {
        LinearLayout box = Ui.box(this);
        final EditText ownerE = Ui.edit(this, getString(R.string.x_new_owner), login);
        final EditText name = Ui.edit(this, getString(R.string.x_new_name), null);
        final EditText desc = Ui.edit(this, getString(R.string.x_label_desc), null);
        final android.widget.CheckBox priv = Ui.check(this, R.string.x_private, true);
        final android.widget.CheckBox all = Ui.check(this, R.string.x_all_branches, false);
        box.addView(ownerE);
        box.addView(name);
        box.addView(desc);
        box.addView(priv);
        box.addView(all);
        new Dlg(this).setTitle(R.string.x_from_template).setView(box)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String o = ownerE.getText().toString().trim();
                    final String n = name.getText().toString().trim();
                    if (o.isEmpty() || n.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    final String ds = desc.getText().toString().trim();
                    run(() -> api.feat().generateFromTemplate(owner, repo, o, n, ds, priv.isChecked(), all.isChecked()));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void renameDialog() {
        if (!requireWrite()) return;
        final EditText name = Ui.edit(this, getString(R.string.x_new_name), repo);
        LinearLayout box = Ui.box(this);
        box.addView(name);
        new Dlg(this).setTitle(R.string.x_rename).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String n = name.getText().toString().trim();
                    if (n.isEmpty() || n.equals(repo)) {
                        Dlg.stay(d);
                        return;
                    }
                    showProgress(getString(R.string.working));
                    bg(() -> {
                        try {
                            api.feat().renameRepo(owner, repo, n);
                        } catch (Exception e) {
                            post(this::hideProgress);
                            throw e;
                        }
                        post(() -> {
                            hideProgress();
                            repo = n;
                            setSubtitle(n);
                            toast(R.string.done_ok);
                            reload();
                        });
                    });
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void transferDialog() {
        if (!requireWrite()) return;
        final EditText newOwner = Ui.edit(this, getString(R.string.x_new_owner), null);
        final EditText newName = Ui.edit(this, getString(R.string.x_new_name_opt), null);
        LinearLayout box = Ui.box(this);
        box.addView(newOwner);
        box.addView(newName);
        new Dlg(this).danger().setTitle(R.string.x_transfer).setView(box)
                .setPositiveButton(R.string.x_transfer, (d, w) -> {
                    final String o = newOwner.getText().toString().trim();
                    final String n = newName.getText().toString().trim();
                    if (o.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    confirm(getString(R.string.x_transfer), getString(R.string.x_transfer_msg, owner + "/" + repo, o),
                            R.string.confirm_ok, () -> {
                                showProgress(getString(R.string.working));
                                bg(() -> {
                                    try {
                                        api.feat().transferRepo(owner, repo, o, n);
                                    } catch (Exception e) {
                                        post(this::hideProgress);
                                        throw e;
                                    }
                                    post(() -> {
                                        hideProgress();
                                        toast(R.string.x_transfer_started);
                                        finish();
                                    });
                                });
                            });
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
