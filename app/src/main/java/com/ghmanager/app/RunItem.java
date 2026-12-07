package com.ghmanager.app;

import androidx.recyclerview.widget.DiffUtil;

import org.json.JSONArray;
import org.json.JSONObject;

final class RunItem {
    final long id;
    final JSONObject run;
    final int[] prog;
    final String now;
    final JSONArray jobs;
    final String sig;

    RunItem(JSONObject run, int[] prog, String now, JSONArray jobs) {
        this.id = run.optLong("id");
        this.run = run;
        this.prog = prog;
        this.now = now;
        this.jobs = jobs;
        this.sig = run.toString() + "|" + (prog == null ? "" : prog[0] + "/" + prog[1]) + "|"
                + (now == null ? "" : now) + "|" + (jobs == null ? "" : jobs.toString());
    }

    static final DiffUtil.ItemCallback<RunItem> DIFF = new DiffUtil.ItemCallback<RunItem>() {
        @Override
        public boolean areItemsTheSame(RunItem a, RunItem b) {
            return a.id == b.id;
        }

        @Override
        public boolean areContentsTheSame(RunItem a, RunItem b) {
            return a.sig.equals(b.sig);
        }
    };
}
