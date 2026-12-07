package com.ghmanager.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

public class StarListsActivity extends ListScreen {
    private String listId;
    private String listName;

    @Override
    protected void onCreate(Bundle b) {
        listId = getIntent().getStringExtra("list");
        listName = getIntent().getStringExtra("name");
        super.onCreate(b);
        if (listId != null) setSubtitle(listName == null ? "" : listName);
    }

    @Override
    protected int titleRes() {
        return R.string.sl_title;
    }

    @Override
    protected boolean userLevel() {
        return true;
    }

    @Override
    protected boolean canAdd() {
        return listId == null;
    }

    @Override
    protected int addDesc() {
        return R.string.sl_new;
    }

    @Override
    protected int emptyRes() {
        return listId == null ? R.string.sl_none : R.string.sl_empty_list;
    }

    @Override
    protected String cacheKey() {
        return "starlists:" + listId;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return listId == null ? api.ext().starLists() : api.ext().starListItems(listId);
    }

    @Override
    protected Row row(JSONObject o) {
        if (listId != null) {
            JSONObject lang = o.optJSONObject("primaryLanguage");
            String sub = o.optInt("stargazerCount") + " ★" + (lang == null ? "" : " · " + lang.optString("name"));
            return new Row(R.drawable.ic_repo, true, o.optString("nameWithOwner", o.optString("name")), sub, o.optBoolean("isPrivate"), true);
        }
        JSONObject items = o.optJSONObject("items");
        String sub = getString(R.string.sl_count, String.valueOf(items == null ? 0 : items.optInt("totalCount")));
        String d = o.optString("description");
        return new Row(R.drawable.ic_star, true, o.optString("name"), d.isEmpty() ? sub : sub + " · " + d, o.optBoolean("isPrivate"), true);
    }

    @Override
    protected void onItem(final JSONObject o) {
        if (listId != null) {
            String full = o.optString("nameWithOwner");
            int cut = full.indexOf('/');
            if (cut <= 0) return;
            Intent i = new Intent(this, BrowserActivity.class);
            i.putExtra("owner", full.substring(0, cut));
            i.putExtra("repo", full.substring(cut + 1));
            startActivity(i);
            return;
        }
        final String id = o.optString("id");
        final String name = o.optString("name");
        choose(name, new String[]{getString(R.string.sl_items), getString(R.string.sl_edit), getString(R.string.delete)}, (d, w) -> {
            if (w == 0) {
                Intent i = new Intent(this, StarListsActivity.class);
                i.putExtra("list", id);
                i.putExtra("name", name);
                startActivity(i);
            } else if (w == 1) editDialog(id, name, o.optString("description"), o.optBoolean("isPrivate"));
            else confirm(name, getString(R.string.sl_delete_msg, name), R.string.delete, () -> write(() -> api.ext().deleteStarList(id)));
        });
    }

    @Override
    protected void onAdd() {
        editDialog(null, null, null, false);
    }

    private void editDialog(final String id, String name, String desc, boolean priv) {
        LinearLayout box = Ui.box(this);
        final EditText n = Ui.edit(this, getString(R.string.sl_name), name);
        final EditText ds = Ui.edit(this, getString(R.string.sl_desc), desc);
        final CheckBox p = Ui.check(this, R.string.sl_private, priv);
        box.addView(n);
        box.addView(ds);
        box.addView(p);
        new Dlg(this).setTitle(id == null ? R.string.sl_new : R.string.sl_edit).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String v = n.getText().toString().trim();
                    if (v.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    final String dv = ds.getText().toString().trim();
                    write(() -> {
                        if (id == null) api.ext().createStarList(v, dv, p.isChecked());
                        else api.ext().updateStarList(id, v, dv, p.isChecked());
                    });
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
