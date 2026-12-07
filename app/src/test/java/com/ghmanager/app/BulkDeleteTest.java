package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class BulkDeleteTest {
    private static List<Long> ids(long... v) {
        List<Long> l = new ArrayList<>();
        for (long x : v) l.add(x);
        return l;
    }

    @Test
    public void classifiesErrors() {
        assertEquals(BulkDelete.NOT_FOUND, BulkDelete.classify(new GitHubApi.ApiException(404, "x")));
        assertEquals(BulkDelete.PERMISSION, BulkDelete.classify(new GitHubApi.ApiException(403, "Forbidden")));
        assertEquals(BulkDelete.RATE, BulkDelete.classify(new GitHubApi.ApiException(403, "API rate limit exceeded")));
        assertEquals(BulkDelete.RATE, BulkDelete.classify(new GitHubApi.ApiException(429, "slow")));
        assertEquals(BulkDelete.SERVER, BulkDelete.classify(new GitHubApi.ApiException(502, "bad")));
        assertEquals(BulkDelete.NETWORK, BulkDelete.classify(new IOException("down")));
        assertEquals(BulkDelete.OTHER, BulkDelete.classify(new RuntimeException("x")));
    }

    @Test
    public void notFoundCountsAsDeleted() {
        BulkDelete.Result r = BulkDelete.run(ids(1, 2), id -> {
            if (id == 1) throw new GitHubApi.ApiException(404, "gone");
        }, null, ms -> { }, 0);
        assertEquals(2, r.ok);
        assertTrue(r.failed.isEmpty());
    }

    @Test
    public void retriesTransientThenSucceeds() {
        final int[] calls = {0};
        final List<Long> waits = new ArrayList<>();
        BulkDelete.Result r = BulkDelete.run(ids(7), id -> {
            if (calls[0]++ < 2) throw new GitHubApi.ApiException(503, "busy");
        }, null, waits::add, 0);
        assertEquals(1, r.ok);
        assertEquals(Arrays.asList(1500L, 3000L), waits);
    }

    @Test
    public void permissionFailureIsReportedAndOthersContinue() {
        BulkDelete.Result r = BulkDelete.run(ids(1, 2, 3), id -> {
            if (id == 2) throw new GitHubApi.ApiException(403, "Resource not accessible");
        }, null, ms -> { }, 0);
        assertEquals(2, r.ok);
        assertEquals(1, r.failed.size());
        assertEquals(2L, r.failed.get(0).id);
        assertEquals(BulkDelete.PERMISSION, r.failed.get(0).kind);
    }

    @Test
    public void longRateLimitStopsAndMarksRemaining() {
        BulkDelete.Result r = BulkDelete.run(ids(1, 2, 3), id -> {
            if (id == 2) {
                GitHubApi.ApiException e = new GitHubApi.ApiException(429, "limit");
                e.waitMs = 300000L;
                throw e;
            }
        }, null, ms -> { }, 0);
        assertEquals(1, r.ok);
        assertEquals(Arrays.asList(2L, 3L), r.failedIds());
    }
}
