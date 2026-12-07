package com.ghmanager.app;

import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

/** Milestones: create, edit, close, reopen and delete. */
public class MilestonesActivity extends ListScreen {
    private static final String[] STATES = {"open", "closed"};

    @Override
    protected int titleRes() {
        return R.string.x_milestones;
    }

    @Override
    protected boolean canAdd() {
        return true;
    }

    @Override
    protected String[] chipLabels() {
        return new String[]{getString(R.string.st_open), getString(R.string.st_closed)};
    }

    @Override
    protected void onAccessChanged() {
        if (btnA1 != null) btnA1.setVisibility(canWrite ? View.VISIBLE : View.GONE);
    }

    @Override
    protected String cacheKey() {
        return "milestones:" + owner + "/" + repo + ":" + STATES[chip];
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().listMilestones(owner, repo, STATES[chip]);
    }

    @Override
    protected Row row(JSONObject o) {
        int open = o.optInt("open_issues");
        int closed = o.optInt("closed_issues");
        int total = open + closed;
        StringBuilder sub = new StringBuilder(getString(R.string.x_milestone_progress, closed, total));
        String due = Fmt.s(o, "due_on");
        if (!due.isEmpty()) sub.append(" · ").append(Fmt.date(due));
        return new Row(R.drawable.ic_target, false, o.optString("title"), sub.toString(), false, canWrite);
    }

    @Override
    protected void onItem(JSONObject o) {
        if (canWrite) dialog(o);
    }

    @Override
    protected void onAdd() {
        dialog(null);
    }

    private void dialog(final JSONObject ex) {
        if (!requireWrite()) return;
        LinearLayout box = Ui.box(this);
        final EditText title = Ui.edit(this, getString(R.string.issue_title), ex == null ? null : ex.optString("title"));
        final EditText desc = Ui.editMulti(this, getString(R.string.issue_body), ex == null ? null : ex.optString("description"), 3);
        String due = ex == null ? "" : Fmt.s(ex, "due_on");
        final EditText dueE = Ui.edit(this, getString(R.string.x_due_hint), due.length() >= 10 ? due.substring(0, 10) : "");
        box.addView(title);
        box.addView(desc);
        box.addView(dueE);
        Dlg dlg = new Dlg(this);
        dlg.setTitle(ex == null ? R.string.x_new_milestone : R.string.edit).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String t = title.getText().toString().trim();
                    final String dd = dueE.getText().toString().trim();
                    if (t.isEmpty() || (!dd.isEmpty() && !dd.matches("\\d{4}-\\d{2}-\\d{2}"))) {
                        Dlg.stay(d);
                        return;
                    }
                    final String ds = desc.getText().toString();
                    write(() -> {
                        String iso = dd.isEmpty() ? null : dd + "T00:00:00Z";
                        if (ex == null) {
                            api.feat().createMilestone(owner, repo, t, ds, iso);
                        } else {
                            JSONObject p = new JSONObject().put("title", t).put("description", ds);
                            p.put("due_on", iso == null ? JSONObject.NULL : iso);
                            api.feat().updateMilestone(owner, repo, ex.optLong("number"), p);
                        }
                    });
                })
                .setNegativeButton(R.string.cancel, null);
        if (ex != null) {
            final boolean isOpen = "open".equals(ex.optString("state"));
            dlg.setNeutralButton(isOpen ? R.string.close_item : R.string.reopen_item, (d, w) -> write(() ->
                    api.feat().updateMilestone(owner, repo, ex.optLong("number"),
                            new JSONObject().put("state", isOpen ? "closed" : "open"))));
        }
        dlg.show();
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        super.onCreate(b);
        listView.setOnItemLongClickListener((p, v, pos, id) -> {
            if (!canWrite || pos < 0 || pos >= shown.size()) return false;
            final JSONObject o = shown.get(pos);
            confirm(o.optString("title"), getString(R.string.x_delete_milestone_msg), R.string.delete,
                    () -> write(() -> api.feat().deleteMilestone(owner, repo, o.optLong("number"))));
            return true;
        });
    }
}
