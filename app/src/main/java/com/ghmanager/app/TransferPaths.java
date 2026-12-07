package com.ghmanager.app;

import java.io.File;

/** Download/GitHubManager - the one place every download of this app ends up. */
final class TransferPaths {
    private TransferPaths() {
    }

    /** Download/GitHubManager - the one place every download of this app ends up. */
    public static File rootDir() {
        return new File(android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS), "GitHubManager");
    }

    /** Download/GitHubManager/<repo> (or the root when no repository is known). */
    public static File saveDir(String repo) {
        File root = rootDir();
        if (repo == null || repo.isEmpty()) return root;
        return new File(root, repo.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_"));
    }
}
