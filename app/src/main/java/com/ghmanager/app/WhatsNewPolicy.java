package com.ghmanager.app;

/** Decides when the "What's new" sheet is shown: once after each update, never on a fresh install. */
final class WhatsNewPolicy {
    private WhatsNewPolicy() {
    }

    static boolean shouldShow(long seenCode, long installedCode, boolean freshInstall) {
        if (installedCode <= 0) return false;
        if (seenCode >= installedCode) return false;
        return !freshInstall;
    }

    /** True when the version code should be stored as seen without showing anything. */
    static boolean markSilently(long seenCode, long installedCode, boolean freshInstall) {
        return installedCode > 0 && seenCode < installedCode && freshInstall;
    }
}
