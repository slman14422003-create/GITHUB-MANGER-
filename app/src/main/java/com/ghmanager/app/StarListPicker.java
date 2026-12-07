package com.ghmanager.app;

import android.content.DialogInterface;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class StarListPicker {
    private StarListPicker() {
    }

    static void show(final BaseRepoActivity a, final String owner, final String repo) {
        a.bg(() -> {
            final JSONObject m = a.api.ext().repoListMembership(owner, repo);
            final JSONObject r = m.optJSONObject("repository");
            final String repoId = r == null ? "" : r.optString("id");
            JSONObject viewer = m.optJSONObject("viewer");
            JSONObject lists = viewer == null ? null : viewer.optJSONObject("lists");
            final JSONArray nodes = lists == null ? new JSONArray() : lists.optJSONArray("nodes");
            a.post(() -> dialog(a, owner, repo, repoId, nodes));
        });
    }

    private static void dialog(final BaseRepoActivity a, String owner, String repo, final String repoId, final JSONArray nodes) {
        if (nodes == null || nodes.length() == 0 || repoId.isEmpty()) {
            a.toast(R.string.sl_no_lists);
            return;
        }
        final String[] names = new String[nodes.length()];
        final boolean[] on = new boolean[nodes.length()];
        final String[] ids = new String[nodes.length()];
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject l = nodes.optJSONObject(i);
            ids[i] = l == null ? "" : l.optString("id");
            names[i] = l == null ? "" : l.optString("name");
            JSONObject items = l == null ? null : l.optJSONObject("items");
            JSONArray in = items == null ? null : items.optJSONArray("nodes");
            for (int k = 0; in != null && k < in.length(); k++) {
                JSONObject x = in.optJSONObject(k);
                if (x != null && repoId.equals(x.optString("id"))) on[i] = true;
            }
        }
        LinearLayout box = Ui.box(a);
        final List<CheckBox> boxes = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            CheckBox c = Ui.check(a, names[i], on[i]);
            boxes.add(c);
            box.addView(c);
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        new Dlg(a).setTitle(a.getString(R.string.sl_pick_title, owner + "/" + repo)).setView(sv)
                .setPositiveButton(R.string.save, (DialogInterface d, int w) -> {
                    final JSONArray sel = new JSONArray();
                    for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).isChecked() && !ids[i].isEmpty()) sel.put(ids[i]);
                    a.bg(() -> {
                        a.api.ext().setRepoLists(repoId, sel);
                        a.post(() -> a.toast(R.string.sl_saved));
                    });
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
