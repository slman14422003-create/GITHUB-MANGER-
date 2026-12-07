package com.ghmanager.app;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

public class KeysActivity extends ListScreen {
    private static final int SSH = 0;
    private static final int GPG = 1;
    private static final int SIGN = 2;
    private static final int VERIFY = 3;
    private static String lastTarget = "";
    private String tOwner = "";
    private String tRepo = "";
    private String tBranch = "main";
    private boolean requireOn;

    @Override
    protected void onCreate(Bundle b) {
        String o = getIntent().getStringExtra("target_owner");
        String r = getIntent().getStringExtra("target_repo");
        String br = getIntent().getStringExtra("target_branch");
        if (o != null && r != null) {
            tOwner = o;
            tRepo = r;
            if (br != null && !br.isEmpty()) tBranch = br;
            chip = VERIFY;
            lastTarget = o + "/" + r + "@" + tBranch;
        } else if (!lastTarget.isEmpty()) {
            applyTarget(lastTarget);
        }
        super.onCreate(b);
    }

    private void applyTarget(String t) {
        int at = t.indexOf('@');
        String full = at < 0 ? t : t.substring(0, at);
        int cut = full.indexOf('/');
        if (cut <= 0 || cut == full.length() - 1) return;
        tOwner = full.substring(0, cut);
        tRepo = full.substring(cut + 1);
        tBranch = at < 0 || at == t.length() - 1 ? "main" : t.substring(at + 1);
    }

    @Override
    protected int titleRes() {
        return R.string.ky_title;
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
    protected int addDesc() {
        return R.string.ky_add;
    }

    @Override
    protected String[] chipLabels() {
        return new String[]{getString(R.string.ky_ssh), getString(R.string.ky_gpg), getString(R.string.ky_sign), getString(R.string.ky_verify)};
    }

    @Override
    protected String cacheKey() {
        return "keys:" + chip + ":" + tOwner + "/" + tRepo + "@" + tBranch;
    }

    @Override
    protected int emptyRes() {
        return chip == VERIFY ? R.string.ky_pick_target : R.string.ky_none;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        if (chip == SSH) return api.listSshKeys();
        if (chip == GPG) return api.ext().gpgKeys();
        if (chip == SIGN) return api.ext().signingKeys();
        JSONArray out = new JSONArray();
        if (tOwner.isEmpty()) return out;
        out.put(new JSONObject().put("_t", "target"));
        boolean on = false;
        boolean denied = false;
        try {
            on = api.ext().requiresSignatures(tOwner, tRepo, tBranch);
        } catch (Exception e) {
            denied = true;
        }
        requireOn = on;
        out.put(new JSONObject().put("_t", "req").put("on", on).put("denied", denied));
        JSONArray commits = api.ext().recentCommits(tOwner, tRepo, tBranch);
        for (int i = 0; i < commits.length(); i++) {
            JSONObject c = commits.optJSONObject(i);
            if (c != null) out.put(c);
        }
        return out;
    }

    @Override
    protected Row row(JSONObject o) {
        if (chip == SSH || chip == SIGN) {
            String k = o.optString("key");
            return new Row(R.drawable.ic_lock, true, o.optString("title"), k.length() > 40 ? k.substring(0, 40) + "…" : k, false, true);
        }
        if (chip == GPG) {
            JSONArray em = o.optJSONArray("emails");
            String mail = em != null && em.length() > 0 && em.optJSONObject(0) != null ? em.optJSONObject(0).optString("email") : "";
            Row r = new Row(R.drawable.ic_shield, true, o.optString("name", o.optString("key_id")), mail, false, true);
            if (o.optBoolean("can_sign")) r.badge(getString(R.string.ky_can_sign), Ui.color(this, R.color.ok));
            return r;
        }
        String t = o.optString("_t");
        if (t.equals("target")) {
            return new Row(R.drawable.ic_branch, true, getString(R.string.ky_target),
                    tOwner.isEmpty() ? getString(R.string.ky_pick_target) : tOwner + "/" + tRepo + "@" + tBranch, false, true);
        }
        if (t.equals("req")) {
            boolean denied = o.optBoolean("denied");
            boolean on = o.optBoolean("on");
            Row r = new Row(R.drawable.ic_shield, true, getString(R.string.ky_require), denied ? getString(R.string.ky_require_fail) : null, false, !denied);
            return r.badge(getString(on ? R.string.ky_require_on : R.string.ky_require_off), Ui.color(this, on ? R.color.ok : R.color.text_secondary));
        }
        JSONObject c = o.optJSONObject("commit");
        JSONObject v = c == null ? null : c.optJSONObject("verification");
        boolean ok = v != null && v.optBoolean("verified");
        String msg = c == null ? "" : c.optString("message");
        int nl = msg.indexOf('\n');
        if (nl >= 0) msg = msg.substring(0, nl);
        String sha = o.optString("sha");
        Row r = new Row(R.drawable.ic_commit, false, msg, (sha.length() > 7 ? sha.substring(0, 7) : sha) + " · " + (ok ? getString(R.string.ky_commit_ok)
                : getString(R.string.ky_commit_bad, v == null ? "unsigned" : v.optString("reason"))), false, false);
        return r.tint(Ui.color(this, ok ? R.color.ok : R.color.warn));
    }

    @Override
    protected void onItem(final JSONObject o) {
        if (chip == VERIFY) {
            String t = o.optString("_t");
            if (t.equals("target")) targetDialog();
            else if (t.equals("req") && !o.optBoolean("denied")) {
                final boolean want = !requireOn;
                write(() -> api.ext().setRequireSignatures(tOwner, tRepo, tBranch, want));
            }
            return;
        }
        final long id = o.optLong("id");
        final String title = o.optString("title", o.optString("name", o.optString("key_id")));
        confirm(title, getString(R.string.ky_delete_msg, title), R.string.delete, () -> write(() -> {
            if (chip == SSH) api.deleteSshKey(id);
            else if (chip == GPG) api.ext().deleteGpgKey(id);
            else api.ext().deleteSigningKey(id);
        }));
    }

    private void targetDialog() {
        LinearLayout box = Ui.box(this);
        final EditText full = Ui.edit(this, getString(R.string.ky_target_hint), tOwner.isEmpty() ? "" : tOwner + "/" + tRepo);
        final EditText br = Ui.edit(this, getString(R.string.ky_branch_hint), tBranch);
        box.addView(full);
        box.addView(br);
        new Dlg(this).setTitle(R.string.ky_target).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String v = full.getText().toString().trim();
                    String b = br.getText().toString().trim();
                    int cut = v.indexOf('/');
                    if (cut <= 0 || cut == v.length() - 1 || v.indexOf('/', cut + 1) >= 0) {
                        toast(R.string.ky_bad_target);
                        Dlg.stay(d);
                        return;
                    }
                    tOwner = v.substring(0, cut);
                    tRepo = v.substring(cut + 1);
                    tBranch = b.isEmpty() ? "main" : b;
                    lastTarget = tOwner + "/" + tRepo + "@" + tBranch;
                    load(true);
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    @Override
    protected void onAdd() {
        if (chip == VERIFY) {
            targetDialog();
            return;
        }
        LinearLayout box = Ui.box(this);
        final EditText title = Ui.edit(this, getString(R.string.ky_key_title), null);
        final EditText key = Ui.editMulti(this, getString(chip == GPG ? R.string.ky_gpg_body : R.string.ky_key_body), null, 4);
        key.setTextDirection(View.TEXT_DIRECTION_LTR);
        box.addView(title);
        box.addView(key);
        new Dlg(this).setTitle(R.string.ky_add).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String t = title.getText().toString().trim();
                    final String k = key.getText().toString().trim();
                    if (k.isEmpty() || (chip != GPG && t.isEmpty())) {
                        Dlg.stay(d);
                        return;
                    }
                    write(() -> {
                        if (chip == SSH) api.addSshKey(t, k);
                        else if (chip == GPG) api.ext().addGpgKey(t, k);
                        else api.ext().addSigningKey(t, k);
                    });
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
