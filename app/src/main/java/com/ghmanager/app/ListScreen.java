package com.ghmanager.app;

import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** A cached, filterable list screen. Subclasses supply the request and the row layout. */
abstract class ListScreen extends BaseRepoActivity {
    protected final List<JSONObject> items = new ArrayList<>();
    protected final List<JSONObject> shown = new ArrayList<>();
    protected int chip = 0;
    private int gen = 0;
    private boolean hasMore = false;
    protected int page = 1;
    protected static final int PER_PAGE = 30;

    protected abstract int titleRes();

    /** Name used for the list cache, include the active filter. */
    protected abstract String cacheKey();

    protected abstract JSONArray fetch() throws Exception;

    protected abstract Row row(JSONObject o);

    protected void onItem(JSONObject o) {
    }

    protected void onAdd() {
    }

    protected int addIcon() {
        return R.drawable.ic_add;
    }

    protected int addDesc() {
        return R.string.add;
    }

    protected boolean canAdd() {
        return false;
    }

    protected boolean paged() {
        return false;
    }

    protected String[] chipLabels() {
        return null;
    }

    protected void onChipChanged() {
    }

    protected boolean userLevel() {
        return false;
    }

    protected void afterLoad(List<JSONObject> data) {
    }

    protected void extraActions() {
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        bindHeader(getString(titleRes()), userLevel() ? "" : repo);
        initList();
        btnRefresh.setOnClickListener(v -> load(true));
        if (canAdd()) action(btnA1, addIcon(), addDesc(), v -> onAdd());
        extraActions();
        listView.setOnItemClickListener((p, v, pos, id) -> {
            if (pos == shown.size() && hasMore) {
                page++;
                load(false);
                return;
            }
            if (pos < 0 || pos >= shown.size()) return;
            onItem(shown.get(pos));
        });
        buildChips();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load(true);
    }

    @Override
    protected boolean hasData() {
        return !items.isEmpty();
    }

    protected void buildChips() {
        String[] labels = chipLabels();
        if (labels == null) return;
        setChipRow(labels, chip, i -> {
            chip = i;
            buildChips();
            onChipChanged();
            load(true);
        });
    }

    protected void load(final boolean reset) {
        if (reset) page = 1;
        final int pg = page;
        final int myGen = ++gen;
        final String key = cacheKey();
        if (pg == 1 && items.isEmpty()) {
            ListCache.Hit hit = ListCache.get(this, key);
            if (hit != null) {
                try {
                    for (int i = 0; i < hit.data.length(); i++) items.add(hit.data.getJSONObject(i));
                    dataAt = hit.at;
                    render();
                } catch (Exception ignored) {
                    items.clear();
                }
            }
        }
        loading(true);
        io.execute(() -> {
            try {
                JSONArray arr = fetch();
                if (arr == null) arr = new JSONArray();
                if (pg == 1) ListCache.put(getApplicationContext(), key, arr);
                final List<JSONObject> tmp = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) tmp.add(o);
                }
                post(() -> {
                    if (myGen != gen) return;
                    loading(false);
                    showStatus(null);
                    if (pg == 1) items.clear();
                    items.addAll(tmp);
                    hasMore = paged() && tmp.size() >= PER_PAGE;
                    dataAt = System.currentTimeMillis();
                    render();
                    afterLoad(tmp);
                });
            } catch (Exception e) {
                if (myGen == gen) fail(e);
            }
        });
    }

    protected boolean accept(JSONObject o) {
        return true;
    }

    protected void render() {
        refreshRows();
        showEmpty(shown.isEmpty(), emptyRes());
    }

    protected int emptyRes() {
        return R.string.nothing_here;
    }

    /** Re-renders without a request, used when a row was enriched in the background. */
    protected void refreshRows() {
        List<Row> rows = new ArrayList<>();
        shown.clear();
        for (JSONObject o : items) {
            if (!accept(o)) continue;
            shown.add(o);
            rows.add(row(o));
        }
        if (hasMore) rows.add(new Row(R.drawable.ic_refresh, false, getString(R.string.load_more), null, false, false));
        adapter.setRows(rows);
    }

    protected void reload() {
        load(true);
    }

    /** Runs a write on the worker thread, then reloads and confirms. */
    protected void write(Job job) {
        showProgress(getString(R.string.working));
        bg(() -> {
            try {
                job.run();
            } catch (Exception e) {
                post(this::hideProgress);
                throw e;
            }
            post(() -> {
                hideProgress();
                toast(R.string.done_ok);
                load(true);
            });
        });
    }
}
