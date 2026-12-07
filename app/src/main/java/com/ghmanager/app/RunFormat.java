package com.ghmanager.app;

import org.json.JSONObject;

final class RunFormat {
    private RunFormat() {
    }

    static final String[] EVENTS = {"push", "pull_request", "workflow_dispatch", "schedule",
            "release", "workflow_run", "repository_dispatch", "issues", "issue_comment", "create", "delete"};
    static final String[] STATUSES = {"queued", "in_progress", "success", "failure", "cancelled",
            "skipped", "timed_out", "action_required", "waiting"};

    static String nz(String v) {
        return v == null ? "" : v;
    }

    static boolean isBad(String state) {
        return "failure".equals(state) || "timed_out".equals(state) || "startup_failure".equals(state);
    }

    static boolean isWaiting(String state) {
        return "queued".equals(state) || "waiting".equals(state) || "pending".equals(state)
                || "requested".equals(state);
    }

    static long runMillis(JSONObject run) {
        long a = Fmt.parse(Fmt.s(run, "run_started_at"));
        long b = Fmt.parse(Fmt.s(run, "updated_at"));
        return a > 0 && b >= a ? b - a : 0;
    }

    static String statusLabel(String value) {
        return Status.label(isConclusion(value) ? "completed" : value, value);
    }

    static boolean isConclusion(String s) {
        return !("queued".equals(s) || "in_progress".equals(s) || "waiting".equals(s));
    }
}
