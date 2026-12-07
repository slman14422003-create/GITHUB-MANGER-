package com.ghmanager.app;

import java.util.List;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Shared plumbing for every repository screen: API client, threading, dialogs, downloads. */
final class RepoRestore {
    private final BaseRepoActivity h;

    RepoRestore(BaseRepoActivity host) {
        this.h = host;
    }

    /** Lets the user save any version (commit sha, tag or branch) of the repository as a ZIP. */
    void downloadVersion(final String ref, String label) {
        String name = (label == null || label.isEmpty()) ? ref : label;
        h.saveAs(h.repo + "-" + name.replaceAll("[^A-Za-z0-9._-]", "-") + ".zip",
                () -> h.api.openZipball(h.owner, h.repo, ref));
    }

    void restoreVersion(String ref, String label, String detail, Runnable after) {
        restoreVersion(h.branch, ref, label, detail, after);
    }

    /**
     * Rolls {@code targetBranch} back to the content of {@code ref} (commit sha or tag) after an
     * explicit confirmation. It adds a new commit, so nothing is lost and the rollback is reversible.
     */
    void restoreVersion(final String targetBranch, final String ref, final String label,
                                  final String detail, final Runnable after) {
        if (!h.requireWrite()) return;
        String msg = h.getString(R.string.restore_msg, label, targetBranch);
        if (detail != null && !detail.isEmpty()) msg = msg + "\n\n" + detail;
        h.confirm(h.getString(R.string.restore_title), msg, R.string.restore_action, () -> {
            if (h.busy) return;
            h.busy = true;
            h.showProgress(h.getString(R.string.restoring));
            h.bg(() -> {
                final String sha = h.api.resolveCommitSha(h.owner, h.repo, ref);
                final String result = h.api.restoreToCommit(h.owner, h.repo, targetBranch, sha,
                        h.getString(R.string.restore_commit_msg, label));
                h.post(() -> {
                    h.hideProgress();
                    if (result == null) {
                        h.info(h.getString(R.string.restore_title), h.getString(R.string.restore_same));
                    } else {
                        h.toast(R.string.restore_done);
                        if (after != null) after.run();
                    }
                });
            });
        });
    }
}
