package com.ghmanager.app;

/** Window size classes (Material breakpoints) and the side padding that keeps content readable. */
final class WindowClass {
    static final int COMPACT = 0;
    static final int MEDIUM = 1;
    static final int EXPANDED = 2;

    static final int MAX_CONTENT_DP = 840;

    private WindowClass() {
    }

    static int widthClass(int widthDp) {
        if (widthDp < 600) return COMPACT;
        if (widthDp < 840) return MEDIUM;
        return EXPANDED;
    }

    static int heightClass(int heightDp) {
        if (heightDp < 480) return COMPACT;
        if (heightDp < 900) return MEDIUM;
        return EXPANDED;
    }

    /** True for a phone in landscape: little height left, so vertical chrome should shrink. */
    static boolean shortHeight(int heightDp) {
        return heightClass(heightDp) == COMPACT;
    }

    /** Horizontal padding (dp, per side) that centres a column of at most {@code maxDp}. */
    static int sidePaddingDp(int widthDp, int maxDp) {
        if (maxDp <= 0 || widthDp <= maxDp) return 0;
        return (widthDp - maxDp) / 2;
    }

    /** Columns for grids: one per 160dp, at least 1, at most 6. */
    static int gridColumns(int widthDp) {
        int n = widthDp / 160;
        if (n < 1) return 1;
        return Math.min(n, 6);
    }
}
