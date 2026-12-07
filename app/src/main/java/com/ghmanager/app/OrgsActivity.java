package com.ghmanager.app;

import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONObject;

public class OrgsActivity extends ListScreen {
    @Override
    protected int titleRes() {
        return R.string.og_title;
    }

    @Override
    protected boolean userLevel() {
        return true;
    }

    @Override
    protected String cacheKey() {
        return "orgs";
    }

    @Override
    protected int emptyRes() {
        return R.string.og_none;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.listOrgs();
    }

    @Override
    protected Row row(JSONObject o) {
        return new Row(R.drawable.ic_user, true, o.optString("login"), o.optString("description"), false, true);
    }

    @Override
    protected void onItem(JSONObject o) {
        Intent i = new Intent(this, OrgActivity.class);
        i.putExtra("org", o.optString("login"));
        startActivity(i);
    }
}
