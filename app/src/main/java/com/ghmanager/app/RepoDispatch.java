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
final class RepoDispatch {
    private final BaseRepoActivity h;

    RepoDispatch(BaseRepoActivity host) {
        this.h = host;
    }

    void dispatchDialog(final long workflowId, final String workflowName, final Runnable after) {
        if (!h.requireWrite()) return;
        h.loading(true);
        // read the workflow file first: the dialog then shows its real inputs (tag, version, options...)
        h.io.execute(() -> {
            String yaml = "";
            String suggested = "";
            try {
                JSONObject wf = h.api.getWorkflow(h.owner, h.repo, workflowId);
                byte[] raw = h.api.getFileBytes(h.owner, h.repo, wf.optString("path"), h.branch, 512 * 1024);
                if (raw != null) yaml = new String(raw, java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception ignored) {
            }
            try {
                suggested = Versions.nextAfter(h.api.listReleases(h.owner, h.repo, 1, 10));
            } catch (Exception ignored) {
            }
            final String fy = yaml;
            final String fs = suggested;
            h.post(() -> {
                h.loading(false);
                DispatchDialog.show(h, h.getString(R.string.run_workflow) + ": " + workflowName, h.branch, fy, fs,
                        (useRef, in, useSemoAi) -> h.bg(() -> {
                            if (useSemoAi) runSemoAiThenDispatch(workflowId, useRef, in, after);
                            else {
                                h.api.dispatchWorkflow(h.owner, h.repo, workflowId, useRef, in);
                                h.post(() -> {
                                    h.toast(R.string.workflow_dispatched);
                                    if (after != null) after.run();
                                });
                            }
                        }), null);
            });
        });
    }

    /**
     * Runs SEMO AI's offline check over {@code useRef} first (committing any safe fixes it finds),
     * then dispatches the workflow regardless of the outcome — a scan problem must never block the
     * user from running their Action. Already on a background thread (called from {@code bg}).
     */
    void runSemoAiThenDispatch(long workflowId, String useRef, JSONObject in, Runnable after) {
        h.post(() -> h.showProgress(h.getString(R.string.semo_ai_scanning)));
        SemoAiRunner.Summary sum = SemoAiRunner.run(h.api, h.owner, h.repo, useRef,
                (cur, total, path) -> h.post(() -> h.updateProgress(cur, total, path)));
        try {
            h.api.dispatchWorkflow(h.owner, h.repo, workflowId, useRef, in);
        } catch (Exception e) {
            h.post(() -> {
                h.hideProgress();
                h.showError(e);
            });
            return;
        }
        h.post(() -> {
            h.hideProgress();
            String summary;
            if (sum.fixed > 0) {
                summary = h.getString(R.string.semo_ai_fixed_n, sum.fixed, sum.scanned)
                        + "\n\n" + android.text.TextUtils.join("\n", sum.fixedPaths);
            } else if (sum.error != null) {
                summary = h.getString(R.string.semo_ai_skip_error, sum.error);
            } else {
                summary = h.getString(R.string.semo_ai_clean, sum.scanned);
            }
            h.toast(R.string.workflow_dispatched);
            Dlg.result(h, sum.error == null, h.getString(R.string.semo_ai_title), summary);
            if (after != null) after.run();
        });
    }
}
