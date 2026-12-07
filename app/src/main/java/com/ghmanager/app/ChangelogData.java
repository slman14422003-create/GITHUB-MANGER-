package com.ghmanager.app;

/** Release notes shown in the changelog screen. Newest entry first; the sheet shows entry 0. */
final class ChangelogData {
    static final class Entry {
        final int titleRes;
        final int itemsRes;

        Entry(int titleRes, int itemsRes) {
            this.titleRes = titleRes;
            this.itemsRes = itemsRes;
        }
    }

    static final Entry[] ENTRIES = {
            new Entry(R.string.cl_title_latest, R.array.cl_items_latest),
            new Entry(R.string.cl_title_prev, R.array.cl_items_prev)
    };

    private ChangelogData() {
    }
}
