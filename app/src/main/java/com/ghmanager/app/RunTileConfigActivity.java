package com.ghmanager.app;

import android.content.Intent;
import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONObject;

public class RunTileConfigActivity extends ListScreen {
    @Override
    protected void onCreate(Bundle b) {
        if (Accounts.active(this) == null) {
            super.onCreate(b);
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        super.onCreate(b);
        setSubtitle(getString(R.string.tl_pick));
    }

    @Override
    protected int titleRes() {
        return R.string.tl_title;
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
        return R.string.tl_remove;
    }

    @Override
    protected int addIcon() {
        return R.drawable.ic_delete;
    }

    @Override
    protected void onAdd() {
        RunTileService.setRepo(this, "");
        toast(R.string.tl_saved);
        finish();
    }

    @Override
    protected String cacheKey() {
        return "tile:repos";
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.listRepos();
    }

    @Override
    protected Row row(JSONObject o) {
        boolean cur = o.optString("full_name").equals(RunTileService.repo(this));
        Row r = new Row(R.drawable.ic_repo, true, o.optString("full_name"), o.optString("description"), o.optBoolean("private"), false);
        return cur ? r.badge("✓", Ui.color(this, R.color.ok)) : r;
    }

    @Override
    protected void onItem(JSONObject o) {
        RunTileService.setRepo(this, o.optString("full_name"));
        toast(R.string.tl_saved);
        finish();
    }
}
