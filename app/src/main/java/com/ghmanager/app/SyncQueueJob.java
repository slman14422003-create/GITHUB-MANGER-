package com.ghmanager.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

public class SyncQueueJob extends JobService {
    static final int JOB_ID = 7422;

    private volatile Thread worker;

    static void schedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null || SyncQueue.pendingCount(c) == 0) return;
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, SyncQueueJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setBackoffCriteria(60000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                    .setPersisted(false)
                    .build());
        } catch (Exception ignored) {
        }
    }

    static void cancel(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js != null) js.cancel(JOB_ID);
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        final Context c = getApplicationContext();
        Thread t = new Thread(() -> {
            boolean again = false;
            try {
                SyncQueue.Outcome o = SyncQueue.run(c);
                again = o.retry > 0 && !o.unauthorized;
            } catch (Exception ignored) {
            } finally {
                jobFinished(params, again);
            }
        }, "sync-queue");
        worker = t;
        t.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        Thread t = worker;
        if (t != null) t.interrupt();
        return true;
    }
}
