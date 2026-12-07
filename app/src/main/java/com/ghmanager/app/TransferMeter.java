package com.ghmanager.app;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** File counter + bytes shared by every worker; reports at most ~5 times a second. */
final class TransferMeter {
    final Transfers.Job job;
    final long totalBytes;
    final int totalFiles;
    final AtomicLong bytes = new AtomicLong();
    final AtomicInteger files = new AtomicInteger();
    private long last;

    TransferMeter(Transfers.Job job, long totalBytes, int totalFiles) {
        this.job = job;
        this.totalBytes = Math.max(1, totalBytes);
        this.totalFiles = totalFiles;
    }

    synchronized void report(String name, boolean force) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (!force && now - last < 200) return;
        last = now;
        job.progressFiles(name, files.get(), totalFiles, Math.max(0, Math.min(bytes.get(), totalBytes)), totalBytes);
    }
}
