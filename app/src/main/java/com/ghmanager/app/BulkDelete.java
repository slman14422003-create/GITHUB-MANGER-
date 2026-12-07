package com.ghmanager.app;

import android.content.Context;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Sequential bulk delete with pacing, retry on rate limit or transient errors, and a per-item result. */
final class BulkDelete {
    static final int RATE = 1;
    static final int PERMISSION = 2;
    static final int NOT_FOUND = 3;
    static final int SERVER = 4;
    static final int NETWORK = 5;
    static final int OTHER = 6;

    private static final long PACE_MS = 300L;
    private static final long MAX_WAIT_MS = 65000L;
    private static final int MAX_TRIES = 3;
    private static final int MAX_LINES = 8;

    interface Op {
        void run(long id) throws Exception;
    }

    interface Label {
        String of(long id);
    }

    interface Progress {
        void step(int index, int total, long id);
    }

    interface Sleeper {
        void sleep(long ms) throws InterruptedException;
    }

    static final class Failure {
        final long id;
        final int kind;
        final String message;

        Failure(long id, int kind, String message) {
            this.id = id;
            this.kind = kind;
            this.message = message == null ? "" : message;
        }
    }

    static final class Result {
        int ok = 0;
        final List<Failure> failed = new ArrayList<>();

        List<Long> failedIds() {
            List<Long> out = new ArrayList<>();
            for (Failure f : failed) out.add(f.id);
            return out;
        }
    }

    private BulkDelete() {
    }

    static int classify(Exception e) {
        if (e instanceof GitHubApi.ApiException) {
            GitHubApi.ApiException a = (GitHubApi.ApiException) e;
            if (RateGate.isRateLimited(a.code, a.waitMs, a.getMessage())) return RATE;
            if (a.code == 404) return NOT_FOUND;
            if (a.code == 401 || a.code == 403) return PERMISSION;
            if (a.code >= 500) return SERVER;
            return OTHER;
        }
        if (e instanceof IOException) return NETWORK;
        return OTHER;
    }

    /** Milliseconds to wait before another attempt, or 0 when the error is not worth retrying. */
    static long retryDelayMs(Exception e, int kind, int tries) {
        if (kind == RATE) {
            long w = e instanceof GitHubApi.ApiException ? ((GitHubApi.ApiException) e).waitMs : 0;
            return RateGate.fallbackWaitMs(w);
        }
        if (kind == SERVER || kind == NETWORK) {
            if (e instanceof IOException) {
                String m = e.getMessage() == null ? "" : e.getMessage();
                if (m.startsWith("Blocked") || m.startsWith("Response too large") || m.equals("Interrupted")) return 0;
            }
            return 1500L << tries;
        }
        return 0;
    }

    static Result run(List<Long> ids, Op op, Progress progress) {
        return run(ids, op, progress, Thread::sleep, PACE_MS);
    }

    static Result run(List<Long> ids, Op op, Progress progress, Sleeper sleeper, long paceMs) {
        Result r = new Result();
        int total = ids.size();
        try {
            for (int i = 0; i < total; i++) {
                long id = ids.get(i);
                if (progress != null) progress.step(i, total, id);
                int tries = 0;
                for (; ; ) {
                    try {
                        op.run(id);
                        r.ok++;
                        break;
                    } catch (Exception e) {
                        int kind = classify(e);
                        if (kind == NOT_FOUND) {
                            r.ok++;
                            break;
                        }
                        long wait = tries < MAX_TRIES ? retryDelayMs(e, kind, tries) : 0;
                        if (wait > 0 && wait <= MAX_WAIT_MS) {
                            tries++;
                            sleeper.sleep(wait);
                            continue;
                        }
                        r.failed.add(new Failure(id, kind, e.getMessage()));
                        if (kind == RATE) {
                            for (int j = i + 1; j < total; j++) r.failed.add(new Failure(ids.get(j), RATE, e.getMessage()));
                            return r;
                        }
                        break;
                    }
                }
                if (i < total - 1 && paceMs > 0) sleeper.sleep(paceMs);
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            for (int j = r.ok + r.failed.size(); j < total; j++) r.failed.add(new Failure(ids.get(j), OTHER, "Interrupted"));
        }
        return r;
    }

    private static String reason(Context c, Failure f) {
        switch (f.kind) {
            case RATE:
                return c.getString(R.string.bulk_reason_rate);
            case PERMISSION:
                return c.getString(R.string.bulk_reason_perm);
            case SERVER:
                return c.getString(R.string.bulk_reason_server);
            case NETWORK:
                return c.getString(R.string.bulk_reason_net);
            default:
                String m = Redact.text(f.message);
                if (m.length() > 80) m = m.substring(0, 80) + "…";
                return m.isEmpty() ? c.getString(R.string.bulk_reason_other) : m;
        }
    }

    static String summary(Context c, Result r, Label label) {
        StringBuilder sb = new StringBuilder();
        sb.append(c.getString(R.string.bulk_summary, r.ok, r.failed.size()));
        int n = Math.min(MAX_LINES, r.failed.size());
        for (int i = 0; i < n; i++) {
            Failure f = r.failed.get(i);
            String name = label == null ? ("#" + f.id) : label.of(f.id);
            sb.append("\n• ").append(name).append(" — ").append(reason(c, f));
        }
        if (r.failed.size() > n) sb.append("\n").append(c.getString(R.string.bulk_more, r.failed.size() - n));
        return sb.toString();
    }

    static void show(final Context c, Result r, Label label, final Runnable retryFailed) {
        final String title = c.getString(r.ok > 0 ? R.string.bulk_title_partial : R.string.bulk_title_failed);
        final String msg = summary(c, r, label);
        new Dlg(c)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton(R.string.bulk_retry_failed, (d, w) -> retryFailed.run())
                .setNeutralButton(R.string.err_copy, (d, w) -> Dlg.copyDetails(c, title, msg, null))
                .setNegativeButton(R.string.close, null)
                .show();
    }
}
