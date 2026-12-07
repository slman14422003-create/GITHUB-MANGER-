package com.ghmanager.app;

import android.content.Context;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

public class TeamActivity extends ListScreen {
    interface TeamSave {
        void save(String name, String desc, String privacy);
    }

    private static final String[] PERMS = {"pull", "triage", "push", "maintain", "admin"};
    private String org;
    private String slug;
    private String teamName;
    private String teamDesc;
    private String privacy;

    @Override
    protected void onCreate(Bundle b) {
        android.content.Intent i = getIntent();
        org = i.getStringExtra("org");
        slug = i.getStringExtra("slug");
        teamName = i.getStringExtra("name");
        teamDesc = i.getStringExtra("desc");
        privacy = i.getStringExtra("privacy");
        if (org == null) org = "";
        if (slug == null) slug = "";
        if (teamName == null) teamName = slug;
        if (teamDesc == null) teamDesc = "";
        if (privacy == null || privacy.isEmpty()) privacy = "closed";
        super.onCreate(b);
        setSubtitle(org + "/" + teamName);
    }

    @Override
    protected int titleRes() {
        return R.string.tm_title;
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
        return R.string.tm_edit;
    }

    @Override
    protected String[] chipLabels() {
        return new String[]{getString(R.string.tm_members), getString(R.string.tm_repos)};
    }

    @Override
    protected String cacheKey() {
        return "team:" + org + ":" + slug + ":" + chip;
    }

    @Override
    protected int emptyRes() {
        return chip == 0 ? R.string.tm_no_members : R.string.tm_no_repos;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return chip == 0 ? api.ext().teamMembers(org, slug) : api.ext().teamRepos(org, slug);
    }

    @Override
    protected Row row(JSONObject o) {
        if (chip == 0) return new Row(R.drawable.ic_user, true, o.optString("login"), null, false, true);
        JSONObject p = o.optJSONObject("permissions");
        String perm = "";
        if (p != null) {
            perm = p.optBoolean("admin") ? PERMS[4] : p.optBoolean("maintain") ? PERMS[3] : p.optBoolean("push") ? PERMS[2]
                    : p.optBoolean("triage") ? PERMS[1] : PERMS[0];
        }
        return new Row(R.drawable.ic_repo, true, o.optString("full_name"), o.optString("role_name", perm), o.optBoolean("private"), true);
    }

    private String[] permLabels() {
        return new String[]{getString(R.string.tm_p_pull), getString(R.string.tm_p_triage), getString(R.string.tm_p_push),
                getString(R.string.tm_p_maintain), getString(R.string.tm_p_admin)};
    }

    @Override
    protected void onItem(final JSONObject o) {
        if (chip == 0) {
            final String login = o.optString("login");
            confirm(login, getString(R.string.tm_remove_member_msg, login), R.string.delete,
                    () -> write(() -> api.ext().removeTeamMember(org, slug, login)));
            return;
        }
        final String full = o.optString("full_name");
        final int cut = full.indexOf('/');
        if (cut <= 0) return;
        final String ro = full.substring(0, cut);
        final String rn = full.substring(cut + 1);
        choose(full, new String[]{getString(R.string.tm_change_perm), getString(R.string.tm_remove)}, (d, w) -> {
            if (w == 0) choose(getString(R.string.tm_perm), permLabels(), (d2, i) -> write(() -> api.ext().setTeamRepo(org, slug, ro, rn, PERMS[i])));
            else confirm(full, getString(R.string.tm_remove_repo_msg, full), R.string.delete, () -> write(() -> api.ext().removeTeamRepo(org, slug, ro, rn)));
        });
    }

    @Override
    protected void onAdd() {
        String[] opts = {getString(R.string.tm_add_member), getString(R.string.tm_add_repo), getString(R.string.tm_edit), getString(R.string.delete)};
        choose(teamName, opts, (d, w) -> {
            if (w == 0) addMember();
            else if (w == 1) addRepo();
            else if (w == 2) editDialog(this, org, teamName, teamDesc, slug, privacy, (n, ds, pv) -> write(() -> {
                api.ext().updateTeam(org, slug, n, ds, pv);
                teamName = n;
                teamDesc = ds;
                privacy = pv;
            }));
            else confirm(teamName, getString(R.string.tm_delete_msg, teamName), R.string.delete, () -> bg(() -> {
                api.ext().deleteTeam(org, slug);
                post(this::finish);
            }));
        });
    }

    private void addMember() {
        LinearLayout box = Ui.box(this);
        final EditText who = Ui.edit(this, getString(R.string.og_invite_hint), null);
        box.addView(who);
        new Dlg(this).setTitle(R.string.tm_add_member).setView(box)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String v = who.getText().toString().trim();
                    if (v.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    choose(getString(R.string.tm_add_member), new String[]{getString(R.string.tm_member), getString(R.string.tm_maintainer)}, (d2, r) ->
                            write(() -> api.ext().addTeamMember(org, slug, v, r == 0 ? "member" : "maintainer")));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void addRepo() {
        LinearLayout box = Ui.box(this);
        final EditText full = Ui.edit(this, getString(R.string.tm_repo_hint), org + "/");
        box.addView(full);
        new Dlg(this).setTitle(R.string.tm_add_repo).setView(box)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String v = full.getText().toString().trim();
                    final int cut = v.indexOf('/');
                    if (cut <= 0 || cut == v.length() - 1 || v.indexOf('/', cut + 1) >= 0) {
                        toast(R.string.tm_bad_repo);
                        Dlg.stay(d);
                        return;
                    }
                    choose(getString(R.string.tm_perm), permLabels(), (d2, i) ->
                            write(() -> api.ext().setTeamRepo(org, slug, v.substring(0, cut), v.substring(cut + 1), PERMS[i])));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    static void editDialog(Context c, String org, String name, String desc, String slug, String privacy, final TeamSave save) {
        LinearLayout box = Ui.box(c);
        final EditText n = Ui.edit(c, c.getString(R.string.tm_name), name);
        final EditText ds = Ui.edit(c, c.getString(R.string.tm_desc), desc);
        final android.widget.CheckBox secret = Ui.check(c, R.string.tm_secret, "secret".equals(privacy));
        box.addView(n);
        box.addView(ds);
        box.addView(secret);
        new Dlg(c).setTitle(name == null ? R.string.tm_new : R.string.tm_edit).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String v = n.getText().toString().trim();
                    if (v.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    save.save(v, ds.getText().toString().trim(), secret.isChecked() ? "secret" : "closed");
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
