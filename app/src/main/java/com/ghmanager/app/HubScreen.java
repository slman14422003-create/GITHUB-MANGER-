package com.ghmanager.app;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

/** A scrolling screen made of section titles and tappable rows. */
abstract class HubScreen extends BaseRepoActivity {
    protected LinearLayout content;

    protected abstract int titleRes();

    /** Runs on a worker thread and must call build() on the UI thread when done. */
    protected abstract void fetchData() throws Exception;

    protected abstract void build();

    protected boolean userLevel() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        bindHeader(getString(titleRes()), userLevel() ? "" : repo);
        content = findViewById(R.id.content);
        btnRefresh.setOnClickListener(v -> reload());
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    @Override
    protected void onAccessChanged() {
        if (content != null && content.getChildCount() > 0) build();
    }

    protected void reload() {
        loading(true);
        io.execute(() -> {
            try {
                fetchData();
                post(() -> {
                    loading(false);
                    showStatus(null);
                    content.removeAllViews();
                    build();
                });
            } catch (Exception e) {
                fail(e);
            }
        });
    }

    protected void section(String title) {
        content.addView(Ui.sectionTitle(this, title));
    }

    protected void note(String text, int colorRes) {
        content.addView(Ui.noteCard(this, text, colorRes));
    }

    protected void text(String text, int sp, int colorRes) {
        content.addView(Ui.body(this, text, sp, colorRes));
    }

    protected View addRow(Row row, View.OnClickListener l) {
        View v = Ui.rowView(this, content, row, l);
        content.addView(v);
        return v;
    }

    protected void run(Job job) {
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
                reload();
            });
        });
    }

    protected int stateColor(int state) {
        switch (state) {
            case ChecksSummary.OK:
                return Ui.color(this, R.color.ok);
            case ChecksSummary.FAIL:
                return Ui.color(this, R.color.bad);
            case ChecksSummary.PENDING:
                return Ui.color(this, R.color.warn);
            default:
                return Ui.color(this, R.color.text_secondary);
        }
    }

    protected String stateLabel(int state) {
        switch (state) {
            case ChecksSummary.OK:
                return getString(R.string.x_check_ok);
            case ChecksSummary.FAIL:
                return getString(R.string.x_check_fail);
            case ChecksSummary.PENDING:
                return getString(R.string.x_check_pending);
            default:
                return getString(R.string.x_check_none);
        }
    }
}
