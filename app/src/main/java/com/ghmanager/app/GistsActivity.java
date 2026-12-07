package com.ghmanager.app;

import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** The signed-in user's gists: create, edit a file, add a file, delete. */
public class GistsActivity extends ListScreen {
    @Override
    protected int titleRes() {
        return R.string.x_gists;
    }

    @Override
    protected boolean userLevel() {
        return true;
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
    protected String cacheKey() {
        return "gists:" + page;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().gists(page);
    }

    private static String firstFile(JSONObject o) {
        JSONObject f = o.optJSONObject("files");
        if (f == null) return "";
        Iterator<String> it = f.keys();
        return it.hasNext() ? it.next() : "";
    }

    @Override
    protected Row row(JSONObject o) {
        String d = o.optString("description");
        JSONObject f = o.optJSONObject("files");
        String sub = (f == null ? 0 : f.length()) + " · " + Fmt.ago(o.optString("updated_at"));
        boolean pub = o.optBoolean("public");
        return new Row(R.drawable.ic_code, true, d.isEmpty() ? firstFile(o) : d, sub, !pub, true)
                .badge(getString(pub ? R.string.x_public : R.string.x_secret_gist),
                        Ui.color(this, pub ? R.color.ok : R.color.text_secondary));
    }

    @Override
    protected void onItem(final JSONObject o) {
        final String id = o.optString("id");
        String[] items = {getString(R.string.x_gist_edit_file), getString(R.string.x_gist_add_file),
                getString(R.string.delete), getString(R.string.open_in_github)};
        choose(o.optString("description", firstFile(o)), items, (d, which) -> {
            if (which == 0) editFile(id);
            else if (which == 1) fileDialog(id, null, "", null);
            else if (which == 2) confirm(getString(R.string.delete), getString(R.string.x_gist_delete_msg),
                    R.string.delete, () -> write(() -> api.feat().deleteGist(id)));
            else openUrl(o.optString("html_url"));
        });
    }

    private void editFile(final String id) {
        showProgress(getString(R.string.working));
        bg(() -> {
            final JSONObject g;
            try {
                g = api.feat().gist(id);
            } catch (Exception e) {
                post(this::hideProgress);
                throw e;
            }
            post(() -> {
                hideProgress();
                final JSONObject files = g.optJSONObject("files");
                if (files == null || files.length() == 0) return;
                final List<String> names = new ArrayList<>();
                Iterator<String> it = files.keys();
                while (it.hasNext()) names.add(it.next());
                choose(getString(R.string.x_gist_edit_file), names.toArray(new String[0]), (d, which) -> {
                    JSONObject f = files.optJSONObject(names.get(which));
                    if (f == null || f.optBoolean("truncated")) {
                        toast(R.string.x_gist_too_big);
                        return;
                    }
                    fileDialog(id, names.get(which), f.optString("content"), g.optString("description"));
                });
            });
        });
    }

    /** oldName null means add a new file to the gist. */
    private void fileDialog(final String id, final String oldName, String content, final String desc) {
        LinearLayout box = Ui.box(this);
        final EditText name = Ui.edit(this, getString(R.string.x_gist_filename), oldName);
        final EditText body = Ui.editMulti(this, getString(R.string.x_gist_content), content, 8);
        box.addView(name);
        box.addView(body);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new Dlg(this).setTitle(oldName == null ? R.string.x_gist_add_file : R.string.x_gist_edit_file).setView(sv)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String n = name.getText().toString().trim();
                    final String c = body.getText().toString();
                    if (n.isEmpty() || c.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    SecretGuard.check(this, n, c, () -> write(() -> {
                        if (oldName == null) api.feat().addGistFile(id, n, c);
                        else api.feat().updateGist(id, desc, oldName, n, c);
                    }));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    @Override
    protected void onAdd() {
        LinearLayout box = Ui.box(this);
        final EditText desc = Ui.edit(this, getString(R.string.x_label_desc), null);
        final EditText name = Ui.edit(this, getString(R.string.x_gist_filename), null);
        final EditText body = Ui.editMulti(this, getString(R.string.x_gist_content), null, 8);
        final CheckBox pub = Ui.check(this, R.string.x_public, false);
        box.addView(desc);
        box.addView(name);
        box.addView(body);
        box.addView(pub);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new Dlg(this).setTitle(R.string.x_gist_new).setView(sv)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String n = name.getText().toString().trim();
                    final String c = body.getText().toString();
                    if (n.isEmpty() || c.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    final String ds = desc.getText().toString().trim();
                    SecretGuard.check(this, n, c, () -> write(() -> api.feat().createGist(ds, pub.isChecked(), n, c)));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
