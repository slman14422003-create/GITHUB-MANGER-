package com.ghmanager.app;

import android.os.Bundle;

import java.util.ArrayList;
import java.util.List;

public class SyncQueueActivity extends BaseRepoActivity {
    private final List<SyncQueue.Item> items = new ArrayList<>();
    private final Runnable changed = this::render;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        bindHeader(getString(R.string.ofl_title), getString(R.string.ofl_title_sub));
        initList();
        btnRefresh.setOnClickListener(v -> sync());
        action(btnA1, R.drawable.ic_upload, R.string.ofl_sync_now, v -> sync());
        listView.setOnItemClickListener((p, v, pos, id) -> {
            if (pos < 0 || pos >= items.size()) return;
            menu(items.get(pos));
        });
        SyncQueue.listen(changed);
        render();
    }

    @Override
    protected void onDestroy() {
        SyncQueue.unlisten(changed);
        super.onDestroy();
    }

    private void sync() {
        if (!Net.online()) {
            toast(R.string.ofl_still_offline);
            return;
        }
        loading(true);
        io.execute(() -> {
            final SyncQueue.Outcome o = SyncQueue.run(this);
            post(() -> {
                loading(false);
                toast(getString(R.string.ofl_sync_result, o.done, o.failed));
                render();
            });
        });
    }

    private void menu(final SyncQueue.Item it) {
        String[] labels = {getString(R.string.ofl_retry), getString(R.string.ofl_delete)};
        choose(it.label, labels, (d, which) -> {
            if (which == 0) {
                SyncQueue.retry(this, it);
                sync();
            } else {
                SyncQueue.remove(this, it.id);
            }
        });
    }

    private void render() {
        items.clear();
        items.addAll(SyncQueue.list(this));
        List<Row> rows = new ArrayList<>();
        for (SyncQueue.Item it : items) {
            boolean failed = "failed".equals(it.state);
            String sub = Fmt.agoMs(it.at) + (failed && !it.error.isEmpty() ? " · " + it.error : "");
            Row r = new Row(failed ? R.drawable.ic_info : R.drawable.ic_clock, false, it.label, sub, false, true);
            r.badge(getString(failed ? R.string.ofl_failed : R.string.ofl_waiting),
                    Ui.color(this, failed ? R.color.bad : R.color.warn));
            rows.add(r);
        }
        adapter.setRows(rows);
        showEmpty(items.isEmpty(), R.string.ofl_empty);
    }
}
