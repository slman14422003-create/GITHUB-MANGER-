package com.ghmanager.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class SecurityCheckActivity extends ListScreen {
    @Override
    protected int titleRes() {
        return R.string.sck_title;
    }

    @Override
    protected boolean userLevel() {
        return true;
    }

    @Override
    protected String cacheKey() {
        return "seccheck:" + accountKey(this);
    }

    @Override
    protected int emptyRes() {
        return R.string.sck_empty;
    }

    private static String accountKey(Context c) {
        String id = Accounts.activeId(c);
        return id == null ? "" : id;
    }

    private static String joinScopes(List<String> list) {
        StringBuilder b = new StringBuilder();
        for (String s : list) {
            if (b.length() > 0) b.append(", ");
            b.append(s);
        }
        return b.toString();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("gh", Context.MODE_PRIVATE);
    }

    @Override
    protected JSONArray fetch() throws Exception {
        Context app = getApplicationContext();
        long now = System.currentTimeMillis();
        JSONObject user = api.getUserMeta();
        JSONArray ssh = api.listSshKeys();
        JSONArray gpg;
        try {
            gpg = api.ext().gpgKeys();
        } catch (Exception e) {
            gpg = new JSONArray();
        }
        JSONArray mails = null;
        try {
            mails = api.listEmails();
        } catch (Exception ignored) {
        }
        SharedPreferences p = prefs(app);
        String bkey = "seck:" + accountKey(app);
        boolean has = p.contains(bkey);
        Set<String> base = SecurityCheck.decode(p.getString(bkey, ""));
        Set<String> cur = new LinkedHashSet<>();
        JSONArray rows = new JSONArray();
        JSONArray body = new JSONArray();
        int issues = 0;

        String tfa = user.has("two_factor_authentication") ? (user.optBoolean("two_factor_authentication") ? "on" : "off") : "unknown";
        if ("off".equals(tfa)) issues++;
        body.put(new JSONObject().put("_t", "tfa").put("v", tfa));

        String scopes = user.optString("_scopes");
        List<String> risky = SecurityCheck.riskyScopes(scopes);
        if (!risky.isEmpty()) issues++;
        body.put(new JSONObject().put("_t", "scopes").put("fg", scopes.isEmpty()).put("risky", joinScopes(risky)));

        int bad = 0;
        if (mails != null) {
            for (int i = 0; i < mails.length(); i++) {
                JSONObject m = mails.optJSONObject(i);
                if (m != null && !m.optBoolean("verified")) bad++;
            }
        }
        if (bad > 0) issues++;
        body.put(new JSONObject().put("_t", "mail").put("bad", bad).put("denied", mails == null));

        for (int i = 0; i < ssh.length(); i++) {
            JSONObject k = ssh.optJSONObject(i);
            if (k == null) continue;
            String id = "s" + k.optLong("id");
            cur.add(id);
            long days = SecurityCheck.ageDays(Fmt.parse(k.optString("created_at")), now);
            boolean isNew = SecurityCheck.isNew(has, base, id);
            boolean old = SecurityCheck.isOld(days);
            if (isNew) issues++;
            if (old) issues++;
            body.put(new JSONObject().put("_t", "ssh").put("id", id).put("title", k.optString("title")).put("days", days).put("new", isNew).put("old", old));
        }
        for (int i = 0; i < gpg.length(); i++) {
            JSONObject k = gpg.optJSONObject(i);
            if (k == null) continue;
            String id = "g" + k.optLong("id");
            cur.add(id);
            long days = SecurityCheck.ageDays(Fmt.parse(k.optString("created_at")), now);
            boolean isNew = SecurityCheck.isNew(has, base, id);
            boolean expired = SecurityCheck.expired(Fmt.parse(k.optString("expires_at")), now);
            if (isNew) issues++;
            if (expired) issues++;
            String name = k.optString("name", "");
            if (name.isEmpty() || "null".equals(name)) name = k.optString("key_id");
            body.put(new JSONObject().put("_t", "gpg").put("id", id).put("title", name).put("days", days).put("new", isNew).put("expired", expired));
        }
        body.put(new JSONObject().put("_t", "review"));

        if (!has) p.edit().putString(bkey, SecurityCheck.encode(cur)).apply();
        rows.put(new JSONObject().put("_t", "sum").put("n", issues));
        for (int i = 0; i < body.length(); i++) rows.put(body.get(i));
        return rows;
    }

    @Override
    protected Row row(JSONObject o) {
        String t = o.optString("_t");
        int ok = Ui.color(this, R.color.ok);
        int warn = Ui.color(this, R.color.warn);
        int bad = Ui.color(this, R.color.bad);
        switch (t) {
            case "sum": {
                int n = o.optInt("n");
                return new Row(R.drawable.ic_shield, true, getString(R.string.sck_summary),
                        n == 0 ? getString(R.string.sck_summary_ok) : getString(R.string.sck_summary_n, n), false, false)
                        .tint(n == 0 ? ok : warn);
            }
            case "tfa": {
                String v = o.optString("v");
                Row r = new Row(R.drawable.ic_lock, true, getString(R.string.sck_tfa), "unknown".equals(v) ? getString(R.string.sck_tfa_unknown) : null, false, false);
                if ("on".equals(v)) return r.badge(getString(R.string.sck_on), ok);
                if ("off".equals(v)) return r.badge(getString(R.string.sck_off), bad);
                return r;
            }
            case "scopes": {
                String risky = o.optString("risky");
                if (o.optBoolean("fg")) return new Row(R.drawable.ic_shield, true, getString(R.string.sck_scopes), getString(R.string.sck_scopes_fg), false, false);
                if (risky.isEmpty()) return new Row(R.drawable.ic_shield, true, getString(R.string.sck_scopes), getString(R.string.sck_scopes_ok), false, false).badge(getString(R.string.sck_good), ok);
                return new Row(R.drawable.ic_shield, true, getString(R.string.sck_scopes), getString(R.string.sck_scopes_risky, risky), false, false).badge(getString(R.string.sck_review_badge), warn);
            }
            case "mail": {
                if (o.optBoolean("denied")) return new Row(R.drawable.ic_clipboard, true, getString(R.string.sck_mail), getString(R.string.sck_mail_denied), false, false);
                int n = o.optInt("bad");
                if (n == 0) return new Row(R.drawable.ic_clipboard, true, getString(R.string.sck_mail), getString(R.string.sck_mail_ok), false, false).badge(getString(R.string.sck_good), ok);
                return new Row(R.drawable.ic_clipboard, true, getString(R.string.sck_mail), getString(R.string.sck_mail_bad, n), false, false).badge(getString(R.string.sck_review_badge), warn);
            }
            case "ssh":
            case "gpg": {
                boolean isSsh = "ssh".equals(t);
                long days = o.optLong("days", -1);
                String sub = days < 0 ? getString(isSsh ? R.string.sck_ssh : R.string.sck_gpg)
                        : getString(isSsh ? R.string.sck_ssh : R.string.sck_gpg) + " · " + getString(R.string.sck_age, (int) days);
                Row r = new Row(isSsh ? R.drawable.ic_lock : R.drawable.ic_shield, true, o.optString("title"), sub, false, true);
                if (o.optBoolean("new")) return r.badge(getString(R.string.sck_new), bad).tint(bad);
                if (o.optBoolean("expired")) return r.badge(getString(R.string.sck_expired), warn).tint(warn);
                if (o.optBoolean("old")) return r.badge(getString(R.string.sck_old), warn).tint(warn);
                return r;
            }
            default:
                return new Row(R.drawable.ic_refresh, true, getString(R.string.sck_review), getString(R.string.sck_review_sub), false, false);
        }
    }

    @Override
    protected void onItem(JSONObject o) {
        String t = o.optString("_t");
        if ("ssh".equals(t) || "gpg".equals(t)) {
            startActivity(new Intent(this, KeysActivity.class));
            return;
        }
        if (!"review".equals(t)) return;
        Set<String> ids = new LinkedHashSet<>();
        for (JSONObject it : items) {
            String id = it.optString("id");
            String ty = it.optString("_t");
            if (("ssh".equals(ty) || "gpg".equals(ty)) && !id.isEmpty()) ids.add(id);
        }
        prefs(this).edit().putString("seck:" + accountKey(this), SecurityCheck.encode(ids)).apply();
        toast(R.string.sck_reviewed);
        load(true);
    }
}
