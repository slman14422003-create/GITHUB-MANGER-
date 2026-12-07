package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/** Matrix jobs grouped by name and a Gantt-style timeline of jobs and steps. */
public class RunInsightsActivity extends HubScreen {
    private long runId;
    private JSONArray jobs = new JSONArray();

    @Override
    protected int titleRes() {
        return R.string.x_run_insights;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        runId = getIntent().getLongExtra("runId", 0);
        super.onCreate(b);
        setSubtitle("#" + runId);
    }

    @Override
    protected void fetchData() throws Exception {
        JSONArray j = api.listJobs(owner, repo, runId);
        jobs = j == null ? new JSONArray() : j;
    }

    @Override
    protected void build() {
        List<JobMatrix.Group> groups = JobMatrix.group(jobs);
        boolean anyMatrix = false;
        for (final JobMatrix.Group g : groups) {
            if (!g.isMatrix()) continue;
            anyMatrix = true;
            int[] c = g.counts();
            section(g.name + " · " + getString(R.string.x_checks_counts, c[0], c[1], c[2]));
            for (final JobMatrix.Entry e : g.entries) {
                int st = ChecksSummary.runState(e.job);
                long s = Fmt.parse(Fmt.s(e.job, "started_at"));
                long en = Fmt.parse(Fmt.s(e.job, "completed_at"));
                String sub = s > 0 && en > s ? Fmt.duration(en - s) : null;
                Row r = new Row(R.drawable.ic_run, false, e.label.isEmpty() ? g.name : e.label, sub, false, true)
                        .tint(stateColor(st)).badge(stateLabel(st), stateColor(st));
                addRow(r, v -> openUrl(Fmt.s(e.job, "html_url")));
            }
        }
        if (!anyMatrix) note(getString(R.string.x_no_matrix), R.color.text_secondary);
        section(getString(R.string.x_timeline));
        StepTimeline.Model m = StepTimeline.build(jobs, System.currentTimeMillis());
        if (m.lanes.isEmpty()) {
            note(getString(R.string.nothing_here), R.color.text_secondary);
        } else {
            content.addView(new GanttView(this, m));
        }
    }
}
