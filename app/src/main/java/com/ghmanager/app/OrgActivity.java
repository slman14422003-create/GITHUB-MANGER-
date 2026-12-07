package com.ghmanager.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

public class OrgActivity extends ListScreen {
    private static final int MEMBERS = 0;
    private static final int ADMINS = 1;
    private static final int PLAIN = 2;
    private static final int TEAMS = 3;
    private static final int ROLES = 4;
    private static final int INVITES = 5;
    private static final String[] REPO_TYPES = {"all", "public", "private", "sources", "forks"};
    private String org;

    @Override
    protected void onCreate(Bundle b) {
        org = getIntent().getStringExtra("org");
        if (org == null) org = "";
        super.onCreate(b);
        setSubtitle(org);
    }

    @Override
    protected int titleRes() {
        return R.string.og_title;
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
        return R.string.og_invite;
    }

    @Override
    protected boolean paged() {
        return chip <= PLAIN || chip == TEAMS || chip > INVITES;
    }

    @Override
    protected String[] chipLabels() {
        return new String[]{getString(R.string.og_members), getString(R.string.og_f_admin), getString(R.string.og_f_member),
                getString(R.string.og_teams), getString(R.string.og_roles), getString(R.string.og_invites),
                getString(R.string.og_repos), getString(R.string.og_f_public), getString(R.string.og_f_private),
                getString(R.string.og_f_sources), getString(R.string.og_f_forks)};
    }

    @Override
    protected String cacheKey() {
        return "org:" + org + ":" + chip + ":" + page;
    }

    @Override
    protected int emptyRes() {
        if (chip == TEAMS) return R.string.og_no_teams;
        if (chip == ROLES) return R.string.og_no_roles;
        if (chip == INVITES) return R.string.og_no_invites;
        if (chip > INVITES) return R.string.og_no_repos;
        return R.string.og_no_members;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        ExtApi x = api.ext();
        if (chip == MEMBERS) return x.orgMembers(org, "all", page);
        if (chip == ADMINS) return x.orgMembers(org, "admin", page);
        if (chip == PLAIN) return x.orgMembers(org, "member", page);
        if (chip == TEAMS) return x.orgTeams(org, page);
        if (chip == ROLES) return x.orgRoles(org);
        if (chip == INVITES) return x.orgInvitations(org);
        return x.orgRepos(org, REPO_TYPES[chip - 6], page);
    }

    @Override
    protected Row row(JSONObject o) {
        if (chip <= PLAIN) return new Row(R.drawable.ic_user, true, o.optString("login"), o.optString("type"), false, true);
        if (chip == TEAMS) {
            Row r = new Row(R.drawable.ic_list, true, o.optString("name"), o.optString("description"), "secret".equals(o.optString("privacy")), true);
            return r.badge(getString(R.string.og_members_count, String.valueOf(o.optInt("members_count"))), Ui.color(this, R.color.info));
        }
        if (chip == ROLES) return new Row(R.drawable.ic_shield, true, o.optString("name"), o.optString("description"), false, false);
        if (chip == INVITES) {
            String who = o.optString("login");
            if (who.isEmpty()) who = o.optString("email");
            return new Row(R.drawable.ic_clock, false, who, o.optString("role"), false, true)
                    .badge(getString(R.string.og_pending), Ui.color(this, R.color.warn));
        }
        return new Row(R.drawable.ic_repo, true, o.optString("name"), o.optString("description"), o.optBoolean("private"), true);
    }

    @Override
    protected void onItem(final JSONObject o) {
        if (chip <= PLAIN) memberMenu(o.optString("login"));
        else if (chip == TEAMS) {
            Intent i = new Intent(this, TeamActivity.class);
            i.putExtra("org", org);
            i.putExtra("slug", o.optString("slug"));
            i.putExtra("name", o.optString("name"));
            i.putExtra("desc", o.optString("description"));
            i.putExtra("privacy", o.optString("privacy"));
            startActivity(i);
        } else if (chip == INVITES) {
            final long id = o.optLong("id");
            choose(o.optString("login", o.optString("email")), new String[]{getString(R.string.og_cancel_invite)},
                    (d, w) -> write(() -> api.ext().cancelInvitation(org, id)));
        } else if (chip > INVITES) {
            Intent i = new Intent(this, BrowserActivity.class);
            i.putExtra("owner", org);
            i.putExtra("repo", o.optString("name"));
            i.putExtra("branch", o.optString("default_branch", "main"));
            startActivity(i);
        }
    }

    private void memberMenu(final String login) {
        String[] opts = {getString(R.string.og_change_role), getString(R.string.og_open_profile), getString(R.string.og_remove_member)};
        choose(login, opts, (d, which) -> {
            if (which == 1) {
                Intent i = new Intent(this, UserProfileActivity.class);
                i.putExtra("login", login);
                startActivity(i);
            } else if (which == 0) {
                bg(() -> {
                    final String cur = api.ext().orgRole(org, login);
                    post(() -> choose(getString(R.string.og_role_current, cur),
                            new String[]{getString(R.string.og_role_member), getString(R.string.og_role_admin)},
                            (d2, w) -> write(() -> api.ext().setOrgRole(org, login, w == 0 ? "member" : "admin"))));
                });
            } else {
                confirm(login, getString(R.string.og_remove_msg, login), R.string.delete,
                        () -> write(() -> api.ext().removeOrgMember(org, login)));
            }
        });
    }

    @Override
    protected void onAdd() {
        choose(org, new String[]{getString(R.string.og_invite), getString(R.string.tm_new)}, (d, w) -> {
            if (w == 0) inviteDialog();
            else TeamActivity.editDialog(this, org, null, null, null, "closed", (n, ds, pv) -> write(() -> api.ext().createTeam(org, n, ds, pv)));
        });
    }

    private void inviteDialog() {
        LinearLayout box = Ui.box(this);
        final EditText who = Ui.edit(this, getString(R.string.og_invite_hint), null);
        box.addView(who);
        new Dlg(this).setTitle(R.string.og_invite).setView(box)
                .setPositiveButton(R.string.og_invite, (d, w) -> {
                    final String v = who.getText().toString().trim();
                    if (v.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    choose(getString(R.string.og_invite_role), new String[]{getString(R.string.og_role_member),
                            getString(R.string.og_role_admin), getString(R.string.og_role_billing)}, (d2, r) ->
                            write(() -> api.ext().invite(org, v, r == 0 ? "direct_member" : r == 1 ? "admin" : "billing_manager")));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
