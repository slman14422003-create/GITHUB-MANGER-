package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

public final class ChecksSummary {
    private ChecksSummary() {
    }

    public static final int NONE = 0;
    public static final int PENDING = 1;
    public static final int FAIL = 2;
    public static final int OK = 3;

    public static int runState(JSONObject run) {
        if (run == null) return NONE;
        if (!"completed".equals(run.optString("status"))) return PENDING;
        String c = run.optString("conclusion");
        switch (c) {
            case "success":
            case "neutral":
            case "skipped":
                return OK;
            case "failure":
            case "timed_out":
            case "cancelled":
            case "action_required":
            case "startup_failure":
            case "stale":
                return FAIL;
            default:
                return NONE;
        }
    }

    public static int statusState(String s) {
        if ("success".equals(s)) return OK;
        if ("failure".equals(s) || "error".equals(s)) return FAIL;
        if ("pending".equals(s)) return PENDING;
        return NONE;
    }

    public static int merge(int a, int b) {
        if (a == FAIL || b == FAIL) return FAIL;
        if (a == PENDING || b == PENDING) return PENDING;
        if (a == OK || b == OK) return OK;
        return NONE;
    }

    public static int of(JSONArray checkRuns, JSONObject combined) {
        int st = NONE;
        if (checkRuns != null) {
            for (int i = 0; i < checkRuns.length(); i++) st = merge(st, runState(checkRuns.optJSONObject(i)));
        }
        if (combined != null && combined.optInt("total_count", 0) > 0) {
            st = merge(st, statusState(combined.optString("state")));
        }
        return st;
    }

    public static int[] counts(JSONArray checkRuns) {
        int ok = 0;
        int fail = 0;
        int pending = 0;
        for (int i = 0; checkRuns != null && i < checkRuns.length(); i++) {
            int s = runState(checkRuns.optJSONObject(i));
            if (s == OK) ok++;
            else if (s == FAIL) fail++;
            else if (s == PENDING) pending++;
        }
        return new int[]{ok, fail, pending};
    }
}
