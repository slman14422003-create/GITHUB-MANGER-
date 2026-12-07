package com.ghmanager.app;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class WidgetConfigActivity extends BaseRepoActivity {
    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private String kind = "workflow";
    private final List<PinnedWorkflows.Item> items = new ArrayList<>();
    private final List<JSONObject> repos = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);
        widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || Accounts.active(this) == null) {
            finish();
            return;
        }
        kind = BuildWidgetProvider.kindOf(BuildWidgetProvider.providerClassOf(this, widgetId));
        setContentView(R.layout.activity_list);
        boolean wf = "workflow".equals(kind);
        bindHeader(getString(wf ? R.string.wdg_pick : R.string.wdg_pick_repo), null);
        initList();
        btnRefresh.setVisibility(android.view.View.GONE);
        listView.setOnItemClickListener((p, v, pos, id) -> {
            if (wf && pos >= 0 && pos < items.size()) pick(items.get(pos));
            else if (!wf && pos >= 0 && pos < repos.size()) pickRepo(repos.get(pos));
        });
        if (wf) {
            items.addAll(PinnedWorkflows.all(this));
            List<Row> rows = new ArrayList<>();
            for (PinnedWorkflows.Item it : items) rows.add(new Row(R.drawable.ic_play, true, it.name, it.full(), false, true));
            adapter.setRows(rows);
            showEmpty(items.isEmpty(), R.string.wdg_pick_empty);
        } else {
            loading(true);
            bg(() -> {
                final JSONArray arr = api.listRepos();
                post(() -> {
                    loading(false);
                    List<Row> rows = new ArrayList<>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        repos.add(o);
                        rows.add(new Row(R.drawable.ic_repo, true, o.optString("full_name"), o.optString("description"), o.optBoolean("private"), true));
                    }
                    adapter.setRows(rows);
                    showEmpty(rows.isEmpty(), R.string.sh_no_repos);
                });
            });
        }
    }

    private void pick(PinnedWorkflows.Item it) {
        BuildWidgetProvider.saveConfig(this, widgetId, it);
        finishPick();
    }

    private void pickRepo(JSONObject r) {
        JSONObject ow = r.optJSONObject("owner");
        BuildWidgetProvider.saveConfig(this, widgetId, kind, ow == null ? "" : ow.optString("login"), r.optString("name"), 0, r.optString("full_name"));
        finishPick();
    }

    private void finishPick() {
        AppWidgetManager mgr = AppWidgetManager.getInstance(this);
        BuildWidgetProvider.render(this, mgr, widgetId);
        WidgetRefreshJob.schedule(this);
        WidgetRefreshJob.runOnce(this);
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));
        finish();
    }
}
