package com.ghmanager.app;

import android.app.Activity;
import android.content.res.Configuration;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Applies window size class rules to an activity: reading width cap on wide windows. */
final class Adaptive {
    /** Screens that use the whole width (editors, diffs, logs, file lists). */
    private static final Set<String> FULL_WIDTH = new HashSet<>(Arrays.asList(
            "EditorActivity", "FileManagerActivity", "FileEditActivity", "CommitDiffActivity",
            "LogActivity", "BrowserActivity", "SafBrowserActivity"));

    private Adaptive() {
    }

    static int widthDp(Activity a) {
        return a.getResources().getConfiguration().screenWidthDp;
    }

    static boolean isLandscape(Activity a) {
        return a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    /** Side padding in pixels for the activity's content area. */
    static int sidePaddingPx(Activity a) {
        if (FULL_WIDTH.contains(a.getClass().getSimpleName())) return 0;
        int dp = WindowClass.sidePaddingDp(widthDp(a), WindowClass.MAX_CONTENT_DP);
        return Math.round(dp * a.getResources().getDisplayMetrics().density);
    }
}
