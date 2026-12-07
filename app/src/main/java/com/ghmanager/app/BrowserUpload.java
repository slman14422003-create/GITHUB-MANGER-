package com.ghmanager.app;

import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.BaseAdapter;
import android.view.ViewGroup;
import android.view.LayoutInflater;
import android.text.Editable;
import android.text.TextWatcher;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

final class BrowserUpload {
    private final BrowserActivity h;

    BrowserUpload(BrowserActivity host) {
        this.h = host;
    }

    private volatile boolean previewCancel;


    void askUploadOptions(final Uri tree, final List<Uri> files) {
        if (!h.requireWrite()) {
            h.pickedRoots = null;
            return;
        }
        LinearLayout box = Ui.box(h);
        final EditText target = Ui.edit(h, h.getString(R.string.dlg_path_hint), h.path);
        target.setTextDirection(View.TEXT_DIRECTION_LTR);
        final EditText msg = Ui.edit(h, h.getString(R.string.default_commit), h.getString(R.string.default_commit));
        final CheckBox includeRoot = Ui.check(h, R.string.include_root_folder, false);
        final CheckBox skipJunk = Ui.check(h, R.string.upload_skip_junk, false);

        box.addView(Ui.field(h, h.getString(R.string.target_folder), target));
        box.addView(Ui.field(h, h.getString(R.string.commit_message), msg));
        if (h.pickedRoots != null && h.pickedFolder) {
            box.addView(includeRoot);
            box.addView(skipJunk);
        }

        new Dlg(h)
                .setTitle(R.string.upload)
                .setView(box)
                .setPositiveButton(R.string.upload, (d, w) -> startUpload(
                        RepoPaths.normalize(target.getText().toString()),
                        msg.getText().toString().trim().isEmpty()
                                ? h.getString(R.string.default_commit) : msg.getText().toString().trim(),
                        includeRoot.isChecked(), h.pickedFolder && skipJunk.isChecked()))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /**
     * Hands the upload to the background service: it keeps running (with a progress notification)
     * when the user leaves this screen or the whole app.
     */
    void startUpload(final String base, final String message, final boolean includeRoot,
                             final boolean skipJunk) {
        if (!h.requireWrite()) {
            h.pickedRoots = null;
            return;
        }
        final List<java.io.File> roots = h.pickedRoots;
        final boolean folderPick = h.pickedFolder;
        h.pickedRoots = null;
        if (roots == null || roots.isEmpty()) return;
        final String b = h.branch;
        final boolean incRoot = folderPick ? includeRoot : true;
        runPreview(roots, base, message, b, incRoot, skipJunk);
    }

    void runPreview(final List<java.io.File> roots, final String base, final String message, final String b,
                            final boolean incRoot, final boolean skipJunk) {
        previewCancel = false;
        h.showProgress(h.getString(R.string.fm_preview_scanning));
        h.io.execute(() -> {
            try {
                final UploadPreview p = TransferUpload.preview(h.api, h.getContentResolver(), h.owner, h.repo, b, base,
                        roots, incRoot, skipJunk, () -> previewCancel);
                h.post(() -> {
                    h.hideProgress();
                    StringBuilder sb = new StringBuilder();
                    sb.append(h.getString(R.string.fm_pv_files, p.files, Fmt.size(p.bytes))).append('\n');
                    sb.append(h.getString(R.string.fm_pv_states, p.fresh, p.changed, p.same)).append('\n');
                    sb.append(h.getString(R.string.fm_pv_upload, p.fresh + p.changed, Fmt.size(p.uploadBytes)));
                    if (p.ignored > 0 || p.tooBig > 0) {
                        sb.append('\n').append(h.getString(R.string.fm_pv_skipped, p.ignored, p.tooBig));
                    }
                    Dlg d = new Dlg(h);
                    d.setTitle(R.string.fm_pv_title);
                    d.setMessage(sb.toString());
                    if (p.fresh + p.changed > 0) {
                        d.setPositiveButton(R.string.upload, (x, w) -> beginUpload(roots, base, message, b, incRoot,
                                skipJunk, false));
                        d.setNegativeButton(R.string.cancel, null);
                    } else {
                        d.setPositiveButton(R.string.close, null);
                        if (p.same > 0) {
                            d.setNeutralButton(R.string.upload_force, (x, w) -> beginUpload(roots, base, message, b,
                                    incRoot, skipJunk, true));
                        }
                    }
                    d.show();
                });
            } catch (final Exception e) {
                h.showError(e, () -> runPreview(roots, base, message, b, incRoot, skipJunk));
            }
        });
    }

    void beginUpload(final List<java.io.File> roots, final String base, final String message, final String b,
                             final boolean incRoot, final boolean skipJunk) {
        beginUpload(roots, base, message, b, incRoot, skipJunk, false);
    }

    void beginUpload(final List<java.io.File> roots, final String base, final String message, final String b,
                             final boolean incRoot, final boolean skipJunk, final boolean force) {
        if (!h.requireWrite()) return;
        SecretGuard.checkRoots(h, roots, incRoot, skipJunk,
                () -> startTransfer(roots, base, message, b, incRoot, skipJunk, force));
    }

    private void startTransfer(final List<java.io.File> roots, final String base, final String message, final String b,
                               final boolean incRoot, final boolean skipJunk, final boolean force) {
        Transfers.start(h.getApplicationContext(), h.getString(R.string.tr_upload_title, h.repo),
                "upload:" + h.owner + "/" + h.repo,
                TransferUpload.upload(h.api, h.owner, h.repo, b, base, message, roots, incRoot, skipJunk, force),
                (job, ok, msg) -> {
                    android.content.Context app = job.app;
                    String first = msg == null ? "" : msg;
                    int nl = first.indexOf('\n');
                    if (nl > 0) first = first.substring(0, nl);
                    Toast.makeText(app, ok ? first : app.getString(R.string.tr_failed) + ": " + first,
                            Toast.LENGTH_LONG).show();
                });
        Toast.makeText(h, R.string.tr_started_bg, Toast.LENGTH_LONG).show();
    }
}
