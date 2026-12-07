package com.ghmanager.app;

import static org.junit.Assert.assertEquals;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class ChecksSummaryTest {
    private static JSONObject run(String status, String conclusion) throws Exception {
        JSONObject o = new JSONObject();
        o.put("status", status);
        if (conclusion != null) o.put("conclusion", conclusion);
        return o;
    }

    @Test
    public void allGreen() throws Exception {
        JSONArray a = new JSONArray().put(run("completed", "success")).put(run("completed", "skipped"));
        assertEquals(ChecksSummary.OK, ChecksSummary.of(a, null));
    }

    @Test
    public void failureWins() throws Exception {
        JSONArray a = new JSONArray().put(run("completed", "success")).put(run("in_progress", null))
                .put(run("completed", "failure"));
        assertEquals(ChecksSummary.FAIL, ChecksSummary.of(a, null));
    }

    @Test
    public void pendingBeatsOk() throws Exception {
        JSONArray a = new JSONArray().put(run("completed", "success")).put(run("queued", null));
        assertEquals(ChecksSummary.PENDING, ChecksSummary.of(a, null));
    }

    @Test
    public void combinedStatusIsMerged() throws Exception {
        JSONObject c = new JSONObject().put("total_count", 2).put("state", "failure");
        assertEquals(ChecksSummary.FAIL, ChecksSummary.of(new JSONArray(), c));
        JSONObject none = new JSONObject().put("total_count", 0).put("state", "pending");
        assertEquals(ChecksSummary.NONE, ChecksSummary.of(new JSONArray(), none));
    }

    @Test
    public void groupsMatrixJobs() throws Exception {
        JSONArray jobs = new JSONArray()
                .put(new JSONObject().put("name", "build (ubuntu, 17)").put("status", "completed").put("conclusion", "success"))
                .put(new JSONObject().put("name", "build (windows, 17)").put("status", "completed").put("conclusion", "failure"))
                .put(new JSONObject().put("name", "lint").put("status", "in_progress"));
        java.util.List<JobMatrix.Group> g = JobMatrix.group(jobs);
        assertEquals(2, g.size());
        assertEquals("build", g.get(0).name);
        assertEquals(2, g.get(0).entries.size());
        assertEquals("ubuntu, 17", g.get(0).entries.get(0).label);
        int[] c = g.get(0).counts();
        assertEquals(1, c[0]);
        assertEquals(1, c[1]);
        assertEquals(false, g.get(1).isMatrix());
    }
}
