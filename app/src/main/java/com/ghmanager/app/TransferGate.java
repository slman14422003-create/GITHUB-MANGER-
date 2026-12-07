package com.ghmanager.app;

/** When one worker is rate limited every worker waits (never hammers GitHub in parallel). */
final class TransferGate {
    volatile long until;

    void hit(long ms) {
        long t = System.currentTimeMillis() + ms;
        if (t > until) until = t;
    }

    void await(Transfers.Job job) throws InterruptedException {
        for (; ; ) {
            long w = until - System.currentTimeMillis();
            if (w <= 0) return;
            job.check();
            Thread.sleep(Math.min(w, 500));
        }
    }
}
