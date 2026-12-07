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

final class BrowserDelete {
    private final BrowserActivity h;

    BrowserDelete(BrowserActivity host) {
        this.h = host;
    }

    void confirmDelete(final JSONObject o) {
        if (!h.requireWrite()) return;
        final String name = o.optString("name");
        final String p = o.optString("path");
        final boolean dir = "dir".equals(o.optString("type"));
        new Dlg(h)
                .setTitle(R.string.delete_title)
                .setMessage(h.getString(R.string.delete_msg, name))
                .setPositiveButton(R.string.delete, (d, w) -> {
                    if (h.busy) return;
                    h.busy = true;
                    h.showProgress(h.getString(R.string.working));
                    final String b = h.branch;
                    h.bg(() -> {
                        List<String> paths = new ArrayList<>();
                        if (dir) paths.addAll(h.api.listFilesUnder(h.owner, h.repo, b, p));
                        else paths.add(p);
                        if (!paths.isEmpty()) {
                            List<GitHubApi.TreeEntry> entries = new ArrayList<>();
                            for (String s : paths) entries.add(new GitHubApi.TreeEntry(s, null));
                            h.api.commitEntries(h.owner, h.repo, b, entries, "Delete " + name);
                        }
                        h.post(() -> {
                            h.hideProgress();
                            h.reloadFresh();
                        });
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
    void confirmDeleteSelected() {
        if (!h.requireWrite()) return;
        final List<JSONObject> chosen = new ArrayList<>();
        for (JSONObject o : h.items) if (h.selected.contains(o.optString("path"))) chosen.add(o);
        if (chosen.isEmpty()) {
            h.toast(R.string.sel_nothing);
            return;
        }
        final int n = chosen.size();
        boolean anyDir = false;
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < n; i++) {
            JSONObject o = chosen.get(i);
            boolean dir = "dir".equals(o.optString("type"));
            if (dir) anyDir = true;
            if (i < 6) {
                if (i > 0) names.append('\n');
                names.append("\u2022 ").append(o.optString("name")).append(dir ? "/" : "");
            }
        }
        if (n > 6) names.append('\n').append(h.getString(R.string.sel_delete_more, n - 6));
        String msg = h.getString(R.string.sel_delete_msg, h.branch) + "\n\n" + names;
        if (anyDir) msg += "\n\n" + h.getString(R.string.sel_delete_dirs_note);
        new Dlg(h)
                .danger()
                .setTitle(h.getString(R.string.sel_delete_title, n))
                .setMessage(msg)
                .setPositiveButton(R.string.delete, (d, w) -> deleteChosen(chosen))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    void deleteChosen(final List<JSONObject> chosen) {
        if (!h.requireWrite()) return;
        if (h.busy) return;
        final int n = chosen.size();
        h.showProgress(h.getString(R.string.sel_delete_progress, n));
        h.busy = true;   // h.showProgress() clears the flag, so it is raised afterwards
        final String b = h.branch;
        h.bg(() -> {
            boolean anyDir = false;
            for (JSONObject o : chosen) if ("dir".equals(o.optString("type"))) anyDir = true;
            // one tree read covers every selected folder
            List<GitHubApi.BlobInfo> all = anyDir ? h.api.listAllBlobs(h.owner, h.repo, b) : null;
            List<String> paths = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (JSONObject o : chosen) {
                String p = o.optString("path");
                if ("dir".equals(o.optString("type"))) {
                    String prefix = p + "/";
                    if (all != null) {
                        for (GitHubApi.BlobInfo bi : all) {
                            if (bi.path.startsWith(prefix) && seen.add(bi.path)) paths.add(bi.path);
                        }
                    }
                } else if (seen.add(p)) {
                    paths.add(p);
                }
            }
            if (!paths.isEmpty()) {
                List<GitHubApi.TreeEntry> entries = new ArrayList<>();
                for (String s : paths) entries.add(new GitHubApi.TreeEntry(s, null));
                String message = n == 1 ? "Delete " + chosen.get(0).optString("name")
                        : h.getString(R.string.sel_delete_msg_commit, n);
                h.api.commitEntries(h.owner, h.repo, b, entries, message);
            }
            final int files = paths.size();
            h.post(() -> {
                h.hideProgress();
                h.exitSelect();
                h.reloadFresh();
                Dlg.result(h, true, h.getString(R.string.done),
                        h.getString(R.string.sel_delete_done, n, files));
            });
        });
    }
}
