package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * User level security hub. GitHub's REST API has no endpoints for active sessions, personal access tokens
 * or authorized OAuth apps, so those open on github.com. SSH keys, deploy keys and organization
 * fine-grained tokens are managed here.
 */
public class AccountSecurityActivity extends HubScreen {
    private JSONArray userKeys = new JSONArray();
    private JSONArray deployKeys = new JSONArray();
    private final List<JSONObject> orgTokens = new ArrayList<>();
    private boolean hasRepo;

    @Override
    protected int titleRes() {
        return R.string.x_account_security;
    }

    @Override
    protected boolean userLevel() {
        return true;
    }

    @Override
    protected void fetchData() throws Exception {
        hasRepo = owner != null && !owner.isEmpty() && repo != null && !repo.isEmpty();
        JSONArray uk = new JSONArray();
        try {
            uk = api.feat().userKeys();
        } catch (Exception ignored) {
        }
        JSONArray dk = new JSONArray();
        if (hasRepo) {
            try {
                dk = api.feat().deployKeys(owner, repo);
            } catch (Exception ignored) {
            }
        }
        List<String> orgs = new ArrayList<>();
        if (hasRepo) orgs.add(owner);
        try {
            JSONArray os = api.listOrgs();
            for (int i = 0; i < os.length() && orgs.size() < 6; i++) {
                String l = os.optJSONObject(i).optString("login");
                if (!l.isEmpty() && !orgs.contains(l)) orgs.add(l);
            }
        } catch (Exception ignored) {
        }
        List<JSONObject> toks = new ArrayList<>();
        for (String org : orgs) {
            try {
                JSONArray a = api.feat().orgTokens(org);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject t = a.optJSONObject(i);
                    if (t == null) continue;
                    t.put("_org", org);
                    toks.add(t);
                }
            } catch (Exception ignored) {
            }
        }
        userKeys = uk;
        deployKeys = dk;
        orgTokens.clear();
        orgTokens.addAll(toks);
    }

    @Override
    protected void build() {
        section(getString(R.string.x_manage_on_github));
        note(getString(R.string.x_no_api_note), R.color.text_secondary);
        web(R.string.x_sessions, "https://github.com/settings/sessions");
        web(R.string.x_pats, "https://github.com/settings/tokens");
        web(R.string.x_oauth_apps, "https://github.com/settings/applications");

        section(getString(R.string.x_ssh_keys));
        if (userKeys.length() == 0) note(getString(R.string.nothing_here), R.color.text_secondary);
        for (int i = 0; i < userKeys.length(); i++) {
            final JSONObject k = userKeys.optJSONObject(i);
            if (k == null) continue;
            String key = k.optString("key");
            String shortKey = key.length() > 28 ? key.substring(0, 28) + "…" : key;
            addRow(new Row(R.drawable.ic_lock, true, k.optString("title", "#" + k.optLong("id")), shortKey, false, true),
                    v -> info(k.optString("title"), k.optString("key")));
        }

        if (hasRepo) {
            section(getString(R.string.x_deploy_keys));
            if (deployKeys.length() == 0) note(getString(R.string.nothing_here), R.color.text_secondary);
            for (int i = 0; i < deployKeys.length(); i++) {
                final JSONObject k = deployKeys.optJSONObject(i);
                if (k == null) continue;
                String sub = k.optBoolean("read_only") ? getString(R.string.x_read_only) : getString(R.string.x_read_write);
                Row dr = new Row(R.drawable.ic_lock, true, k.optString("title"), sub, false, true);
                if (k.optBoolean("verified")) dr.badge(getString(R.string.x_verified), Ui.color(this, R.color.ok));
                addRow(dr,
                        v -> confirm(k.optString("title"), getString(R.string.x_revoke_msg), R.string.x_revoke,
                                () -> run(() -> api.feat().deleteDeployKey(owner, repo, k.optLong("id")))));
            }
        }

        section(getString(R.string.x_org_tokens));
        if (orgTokens.isEmpty()) note(getString(R.string.x_org_tokens_none), R.color.text_secondary);
        for (final JSONObject t : orgTokens) {
            JSONObject ow = t.optJSONObject("owner");
            String sub = t.optString("_org") + (ow == null ? "" : " · " + ow.optString("login"))
                    + (t.isNull("token_last_used_at") ? "" : " · " + Fmt.ago(t.optString("token_last_used_at")));
            String name = t.optString("token_name");
            if (name.isEmpty() || "null".equals(name)) name = "#" + t.optLong("id");
            addRow(new Row(R.drawable.ic_shield, true, name, sub, false, true),
                    v -> confirm(t.optString("_org"), getString(R.string.x_revoke_msg), R.string.x_revoke,
                            () -> run(() -> api.feat().revokeOrgToken(t.optString("_org"), t.optLong("id")))));
        }
    }

    private void web(int titleRes, final String url) {
        addRow(new Row(R.drawable.ic_open, true, getString(titleRes), null, false, true), v -> openUrl(url));
    }
}
