package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class StepTimeline {
    private StepTimeline() {
    }

    public static final class Lane {
        public final String label;
        public final long start;
        public final long end;
        public final int state;
        public final boolean job;
        public final boolean running;

        Lane(String label, long start, long end, int state, boolean job, boolean running) {
            this.label = label;
            this.start = start;
            this.end = end;
            this.state = state;
            this.job = job;
            this.running = running;
        }

        public long duration() {
            return Math.max(0, end - start);
        }
    }

    public static final class Model {
        public long t0;
        public long t1;
        public final List<Lane> lanes = new ArrayList<>();

        public long span() {
            return Math.max(1, t1 - t0);
        }
    }

    public static Model build(JSONArray jobs, long now) {
        Model m = new Model();
        m.t0 = Long.MAX_VALUE;
        m.t1 = 0;
        for (int i = 0; jobs != null && i < jobs.length(); i++) {
            JSONObject j = jobs.optJSONObject(i);
            if (j == null) continue;
            long js = Fmt.parse(Fmt.s(j, "started_at"));
            if (js <= 0) continue;
            boolean jrun = !"completed".equals(j.optString("status"));
            long je = Fmt.parse(Fmt.s(j, "completed_at"));
            if (je <= 0 || jrun) je = Math.max(js, now);
            m.lanes.add(new Lane(j.optString("name"), js, je, ChecksSummary.runState(j), true, jrun));
            m.t0 = Math.min(m.t0, js);
            m.t1 = Math.max(m.t1, je);
            JSONArray steps = j.optJSONArray("steps");
            for (int k = 0; steps != null && k < steps.length(); k++) {
                JSONObject s = steps.optJSONObject(k);
                if (s == null) continue;
                long ss = Fmt.parse(Fmt.s(s, "started_at"));
                if (ss <= 0) continue;
                boolean srun = !"completed".equals(s.optString("status"));
                long se = Fmt.parse(Fmt.s(s, "completed_at"));
                if (se <= 0 || srun) se = Math.max(ss, now);
                m.lanes.add(new Lane(s.optString("name"), ss, se, ChecksSummary.runState(s), false, srun));
                m.t0 = Math.min(m.t0, ss);
                m.t1 = Math.max(m.t1, se);
            }
        }
        if (m.t0 == Long.MAX_VALUE) {
            m.t0 = 0;
            m.t1 = 1;
        }
        return m;
    }
}
