package com.ghmanager.app;

import android.app.Activity;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Warns before content with likely secrets is pushed or committed. */
final class SecretGuard {
    private SecretGuard() {
    }

    /** Runs on the UI thread; proceed runs at once when nothing was found or after "Push anyway". */
    static void check(Activity a, String file, String text, Runnable proceed) {
        List<SecretScan.Finding> fs = SecretScan.scan(file, text);
        if (fs.isEmpty()) {
            proceed.run();
            return;
        }
        warn(a, fs, proceed);
    }

    /** Scans the picked files off the UI thread, then warns or proceeds on the UI thread. */
    static void checkRoots(final Activity a, final List<File> roots, final boolean includeRoot, final boolean skipJunk,
                           final Runnable proceed) {
        new Thread(() -> {
            List<SecretScan.Finding> res;
            try {
                res = TransferUpload.scanRoots(a.getContentResolver(), roots, includeRoot, skipJunk);
            } catch (Exception e) {
                res = new ArrayList<>();
            }
            final List<SecretScan.Finding> fs = res;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (fs.isEmpty()) proceed.run();
                else warn(a, fs, proceed);
            });
        }).start();
    }

    static void warn(Activity a, List<SecretScan.Finding> fs, Runnable proceed) {
        new Dlg(a).setTitle(R.string.x_secret_warn_title)
                .setMessage(a.getString(R.string.x_secret_warn_msg) + "\n\n" + SecretScan.summary(fs, 12))
                .setPositiveButton(R.string.x_push_anyway, (d, w) -> proceed.run())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
