package com.ghmanager.app;

import android.content.Intent;
import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONObject;

public class FollowListActivity extends ListScreen {
    private String login;
    private boolean followers;

    @Override
    protected void onCreate(Bundle b) {
        Intent i = getIntent();
        login = i.getStringExtra("login");
        if (login == null) login = "";
        followers = !"following".equals(i.getStringExtra("mode"));
        super.onCreate(b);
        setSubtitle(login);
    }

    @Override
    protected int titleRes() {
        return followers ? R.string.pf_followers : R.string.pf_following;
    }

    @Override
    protected boolean userLevel() {
        return true;
    }

    @Override
    protected boolean paged() {
        return true;
    }

    @Override
    protected int emptyRes() {
        return R.string.pf_none_follow;
    }

    @Override
    protected String cacheKey() {
        return "fol:" + login + ":" + followers + ":" + page;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return followers ? api.ext().followers(login, page) : api.ext().following(login, page);
    }

    @Override
    protected Row row(JSONObject o) {
        return new Row(R.drawable.ic_user, true, o.optString("login"), o.optString("type"), false, true);
    }

    @Override
    protected void onItem(JSONObject o) {
        Intent i = new Intent(this, UserProfileActivity.class);
        i.putExtra("login", o.optString("login"));
        startActivity(i);
    }
}
